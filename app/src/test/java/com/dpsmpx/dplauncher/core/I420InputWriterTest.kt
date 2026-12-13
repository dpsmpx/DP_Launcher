// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import java.nio.ByteBuffer
import org.junit.Assert.*
import org.junit.Test

private fun referenceI420(pixels:IntArray,w:Int,h:Int,target:ByteArray){
    val area=w*h
    for(i in pixels.indices){
        val p=pixels[i];val r=p ushr 16 and 255;val g=p ushr 8 and 255;val b=p and 255
        target[i]=(((66*r+129*g+25*b+128) shr 8)+16).coerceIn(16,235).toByte()
    }
    for(y in 0 until h step 2)for(x in 0 until w step 2){
        var r=0;var g=0;var b=0
        for(dy in 0..1)for(dx in 0..1){
            val p=pixels[(y+dy)*w+x+dx]
            r+=p ushr 16 and 255;g+=p ushr 8 and 255;b+=p and 255
        }
        r=(r+2)/4;g=(g+2)/4;b=(b+2)/4
        val i=y/2*(w/2)+x/2
        target[area+i]=(((-38*r-74*g+112*b+128) shr 8)+128).coerceIn(16,240).toByte()
        target[area+area/4+i]=(((112*r-94*g-18*b+128) shr 8)+128).coerceIn(16,240).toByte()
    }
}

class I420InputWriterTest{
    @Test fun productionConversionMatchesFormerFormula(){
        val random=java.util.Random(192)
        for((w,h) in listOf(2 to 2,8 to 4,18 to 32,1280 to 720,720 to 1280)){
            val pixels=IntArray(w*h){random.nextInt()}
            val expected=ByteArray(w*h*3/2)
            val actual=expected.clone()
            referenceI420(pixels,w,h,expected)
            ShortVideoPolicy.rgbToI420(pixels,w,h,actual)
            assertArrayEquals(expected,actual)
        }
    }
    @Test fun alphaIgnoredAndInvalidDimensionsRejected(){
        val pixels=intArrayOf(0x00123456,0xff123456.toInt(),0x80123456.toInt(),0x40123456)
        val expected=ByteArray(6)
        referenceI420(pixels,2,2,expected)
        val actual=ByteArray(6)
        SdrI420.convert(pixels,2,2,actual)
        assertArrayEquals(expected,actual)
        assertThrows(IllegalArgumentException::class.java){SdrI420.convert(pixels,1,4,actual)}
        assertThrows(IllegalArgumentException::class.java){SdrI420.convert(pixels,2,2,ByteArray(5))}
    }
    @Test fun packedPlanarAndSemiplanarWithBoundedChunks(){
        val w=128;val h=128;val area=w*h
        val source=ByteArray(area*3/2){(it*37+it/11).toByte()}
        val writer=I420InputWriter(w,h)
        val buffer=ByteBuffer.allocateDirect(source.size+4)
        repeat(2){pass->
            buffer.clear();buffer.position(2)
            writer.packed(source,buffer,planar=pass==0)
            assertEquals(source.size+2,buffer.position())
            val bytes=ByteArray(source.size);buffer.position(2);buffer.get(bytes)
            if(pass==0)assertArrayEquals(source,bytes)else{
                assertArrayEquals(source.copyOfRange(0,area),bytes.copyOfRange(0,area))
                for(i in 0 until area/4){
                    assertEquals(source[area+i],bytes[area+2*i])
                    assertEquals(source[area+area/4+i],bytes[area+2*i+1])
                }
            }
        }
    }
    @Test fun flexiblePaddedLumaAndOverlappingChromaPreservePadding(){
        val source=ByteArray(24){(it+1).toByte()}
        val y=ByteBuffer.allocateDirect(30).apply{for(i in 0 until capacity())put(i,99);position(1)}
        val uv=ByteBuffer.allocate(16).apply{for(i in 0 until capacity())put(i,99)}
        val u=uv.duplicate().apply{position(2)}
        val v=uv.duplicate().apply{position(3)}
        val writer=I420InputWriter(4,4)
        writer.flexible(source,I420InputWriter.Plane(y,7,1),I420InputWriter.Plane(u,7,2),I420InputWriter.Plane(v,7,2))
        for(i in 0 until 30){
            val row=(i-1)/7;val col=(i-1)%7
            val value=if(i>=1&&row in 0..3&&col in 0..3)source[row*4+col]else 99.toByte()
            assertEquals(value,y.get(i))
        }
        for(i in 0 until 16){
            val row=(i-2)/7;val col=(i-2)%7
            val value=if(i>=2&&row in 0..1&&col in 0..3)source[16+col/2+row*2+(col%2)*4]else 99.toByte()
            assertEquals(value,uv.get(i))
        }
        assertEquals(1,y.position());assertEquals(2,u.position());assertEquals(3,v.position())
    }
    @Test fun invalidThirdPlaneDoesNotModifyFirstTwo(){
        val y=ByteBuffer.wrap(ByteArray(16){77})
        val u=ByteBuffer.wrap(ByteArray(4){77})
        val v=ByteBuffer.allocate(3)
        val writer=I420InputWriter(4,4)
        val source=ByteArray(24)
        assertThrows(IllegalArgumentException::class.java){
            writer.flexible(source,I420InputWriter.Plane(y,4,1),I420InputWriter.Plane(u,2,1),I420InputWriter.Plane(v,2,1))
        }
        assertArrayEquals(ByteArray(16){77},y.array());assertArrayEquals(ByteArray(4){77},u.array())
        assertThrows(IllegalArgumentException::class.java){
            writer.flexible(source,I420InputWriter.Plane(y,4,1),I420InputWriter.Plane(u,2,1),I420InputWriter.Plane(ByteBuffer.allocate(4).asReadOnlyBuffer(),2,1))
        }
        assertArrayEquals(ByteArray(16){77},y.array())
    }
    @Test fun packedFailureLeavesPositionAndBytesUnchanged(){
        val writer=I420InputWriter(2,2)
        val destination=ByteBuffer.wrap(ByteArray(6){99}).apply{position(1)}
        assertThrows(IllegalArgumentException::class.java){writer.packed(ByteArray(6),destination,false)}
        assertEquals(1,destination.position())
        assertArrayEquals(ByteArray(6){99},destination.array())
        assertThrows(IllegalArgumentException::class.java){writer.packed(ByteArray(6),ByteBuffer.allocate(6).asReadOnlyBuffer(),true)}
    }
}
