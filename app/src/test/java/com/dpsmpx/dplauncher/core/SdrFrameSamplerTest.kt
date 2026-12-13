// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import java.nio.ByteBuffer
import org.junit.Assert.*
import org.junit.Test

class SdrFrameSamplerTest{
    @Test fun lookupTablesMatchOriginalRounding(){
        val edges=listOf(0,1,15,16,17,63,127,128,129,191,234,235,236,254,255)
        val random=java.util.Random(189)
        for(standard in listOf(1,2,6,0))for(full in listOf(false,true)){
            val table=SdrYuvRgb(standard,full)
            for(y in edges)for(u in edges)for(v in edges)
                assertEquals(ShortVideoPolicy.yuvToRgb(y,u,v,standard,full),table.rgb(y,u,v))
            repeat(20000){
                val y=random.nextInt(256);val u=random.nextInt(256);val v=random.nextInt(256)
                assertEquals(ShortVideoPolicy.yuvToRgb(y,u,v,standard,full),table.rgb(y,u,v))
            }
        }
    }
    private fun buffer(size:Int,start:Int,limit:Int)=ByteBuffer.allocate(size).apply{
        for(i in 0 until size)put(i,((i*37+11) and 255).toByte())
        position(start);limit(limit)
    }
    @Test fun croppedPaddedAndInterleavedPlanesMatchReference(){
        val y=buffer(64,3,61)
        val u=buffer(40,2,38)
        val v=buffer(40,3,39)
        val table=SdrYuvRgb(1,false)
        val output=IntArray(6)
        var checkpoints=0
        Yuv420FrameSampler.render(Yuv420FrameSampler.Plane(y,9,1),Yuv420FrameSampler.Plane(u,8,2),
            Yuv420FrameSampler.Plane(v,8,2),1,1,5,4,3,2,output,table){checkpoints++}
        for(row in 0 until 2)for(col in 0 until 3){
            val sx=1+col*5/3;val sy=1+row*4/2
            val expected=ShortVideoPolicy.yuvToRgb(y.get(3+sy*9+sx).toInt() and 255,
                u.get(2+sy/2*8+sx/2*2).toInt() and 255,v.get(3+sy/2*8+sx/2*2).toInt() and 255,1,false)
            assertEquals(expected,output[row*3+col])
        }
        assertEquals(2,checkpoints);assertEquals(3,y.position());assertEquals(2,u.position());assertEquals(3,v.position())
    }
    @Test fun oddDimensionsAndLastAccessibleByte(){
        val y=ByteBuffer.wrap(ByteArray(9){(16+it).toByte()})
        val u=ByteBuffer.wrap(ByteArray(4){128.toByte()})
        val v=ByteBuffer.wrap(ByteArray(4){128.toByte()})
        val result=IntArray(9)
        Yuv420FrameSampler.render(Yuv420FrameSampler.Plane(y,3,1),Yuv420FrameSampler.Plane(u,2,1),
            Yuv420FrameSampler.Plane(v,2,1),0,0,3,3,3,3,result,SdrYuvRgb(2,false)){}
        for(i in result.indices)assertEquals(ShortVideoPolicy.yuvToRgb(16+i,128,128,2,false),result[i])
    }
    @Test fun rejectsTruncatedPlanesAndOverflowBeforeWriting(){
        val plane=Yuv420FrameSampler.Plane(ByteBuffer.allocate(4),2,1)
        val result=IntArray(4){42}
        assertThrows(IllegalArgumentException::class.java){
            Yuv420FrameSampler.render(plane,plane,plane,1,1,2,2,2,2,result,SdrYuvRgb(2,false)){}
        }
        assertArrayEquals(IntArray(4){42},result)
        assertThrows(IllegalArgumentException::class.java){
            Yuv420FrameSampler.render(plane,plane,plane,Int.MAX_VALUE,0,2,2,2,2,result,SdrYuvRgb(2,false)){}
        }
    }
    @Test fun bulkAndDirectMatchOnReadOnlyDirectSlices(){
        val y=ByteBuffer.allocateDirect(100).apply{
            for(i in 0 until capacity())put(i,(i*17).toByte())
            position(7);limit(97)
        }.slice().asReadOnlyBuffer().apply{position(3)}
        val u=ByteBuffer.allocateDirect(60).apply{
            for(i in 0 until capacity())put(i,(i*31).toByte())
            position(5);limit(59)
        }.slice().asReadOnlyBuffer().apply{position(2)}
        val v=u.duplicate().apply{position(3)}
        val yp=Yuv420FrameSampler.Plane(y,12,1)
        val up=Yuv420FrameSampler.Plane(u,12,2)
        val vp=Yuv420FrameSampler.Plane(v,12,2)
        val expected=IntArray(12);val actual=IntArray(12)
        val colors=SdrYuvRgb(6,true)
        Yuv420FrameSampler.render(yp,up,vp,1,1,7,5,4,3,expected,colors,bulkRows=false){}
        Yuv420FrameSampler.render(yp,up,vp,1,1,7,5,4,3,actual,colors){}
        assertArrayEquals(expected,actual)
        assertEquals(3,y.position());assertEquals(2,u.position());assertEquals(3,v.position())
    }
    @Test fun extraordinaryStrideUsesBoundedAbsoluteReads(){
        val y=ByteBuffer.allocate(20001).apply{put(0,16);put(20000,235.toByte())}
        val u=ByteBuffer.wrap(byteArrayOf(128.toByte()))
        val v=ByteBuffer.wrap(byteArrayOf(128.toByte()))
        val output=IntArray(2)
        Yuv420FrameSampler.render(Yuv420FrameSampler.Plane(y,20001,20000),Yuv420FrameSampler.Plane(u,1,1),
            Yuv420FrameSampler.Plane(v,1,1),0,0,2,1,2,1,output,SdrYuvRgb(2,false)){}
        assertArrayEquals(intArrayOf(0xff000000.toInt(),0xffffffff.toInt()),output)
    }
    @Test fun repeatedChromaRowsAndDifferentStridesMatchReference(){
        val y=buffer(80,1,80);val u=buffer(40,2,40);val v=buffer(40,3,40)
        val colors=SdrYuvRgb(2,false)
        val output=IntArray(20)
        Yuv420FrameSampler.render(Yuv420FrameSampler.Plane(y,9,1),Yuv420FrameSampler.Plane(u,5,1),
            Yuv420FrameSampler.Plane(v,9,2),1,0,5,4,5,4,output,colors){}
        for(row in 0 until 4)for(col in 0 until 5){
            val sx=col+1
            assertEquals(ShortVideoPolicy.yuvToRgb(y.get(1+row*9+sx).toInt() and 255,
                u.get(2+row/2*5+sx/2).toInt() and 255,v.get(3+row/2*9+sx/2*2).toInt() and 255,2,false),output[row*5+col])
        }
    }
    @Test fun checksCancellationPerRow(){
        val y=Yuv420FrameSampler.Plane(ByteBuffer.allocate(16),4,1)
        val uv=Yuv420FrameSampler.Plane(ByteBuffer.allocate(4),2,1)
        var calls=0
        assertThrows(InterruptedException::class.java){
            Yuv420FrameSampler.render(y,uv,uv,0,0,4,4,4,4,IntArray(16),SdrYuvRgb(2,false)){
                if(++calls==2)throw InterruptedException()
            }
        }
        assertEquals(2,calls)
    }
}
