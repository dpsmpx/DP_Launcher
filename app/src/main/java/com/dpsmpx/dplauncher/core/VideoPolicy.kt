// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import java.io.InputStream
import java.io.OutputStream
import kotlin.math.max

object VideoPolicy{
    const val MAX_BYTES=256*1024*1024
    const val MAX_SOURCE_BYTES=1024*1024*1024
    const val MAX_SIDE=4096
    const val MAX_PIXELS=3840*2160
    const val MAX_DURATION_US=1_800_000_000L
    const val MAX_SOURCE_DURATION_MS=7_200_000L
    const val MAX_FPS=60
    const val MAX_SAMPLES=MAX_FPS*1800
    fun copy(input:InputStream,output:OutputStream,limit:Int=MAX_BYTES):Long{
        require(limit in 1..MAX_SOURCE_BYTES)
        var total=0L
        val buffer=ByteArray(32768)
        while(true){
            check(!Thread.currentThread().isInterrupted)
            val n=input.read(buffer)
            if(n<0)break
            require(n>0&&total+n<=limit)
            output.write(buffer,0,n);total+=n
        }
        require(total>0)
        return total
    }
    fun validate(width:Int,height:Int,durationUs:Long,reportedFps:Int?,samples:Int){
        require(width in 1..MAX_SIDE&&height in 1..MAX_SIDE&&width.toLong()*height<=MAX_PIXELS)
        require(durationUs in 1..MAX_DURATION_US)
        require(reportedFps==null||reportedFps in 1..MAX_FPS)
        require(samples in 1..MAX_SAMPLES)
        require(samples<=(durationUs*MAX_FPS+999999)/1000000+2)
    }
    fun playing(visible:Boolean,ready:Boolean,interactive:Boolean,powerSave:Boolean,still:Boolean,speed:Int)=
        visible&&ready&&interactive&&!powerSave&&!still&&speed>0
    fun cropScale(width:Int,height:Int,videoWidth:Int,videoHeight:Int):Pair<Float,Float>{
        require(width>0&&height>0&&videoWidth>0&&videoHeight>0)
        val scale=max(width.toFloat()/videoWidth,height.toFloat()/videoHeight)
        return scale*videoWidth/width to scale*videoHeight/height
    }
}
