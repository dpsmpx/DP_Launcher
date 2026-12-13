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
