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
    internal enum class HomeAction{PLAY,RETAIN_PAUSED,RELEASE}
    /** Preview ignores home selection and still/speed settings, but never power
     * or Surface eligibility. Only a prepared home decoder can be retained. */
    internal fun homeAction(visible:Boolean,ready:Boolean,interactive:Boolean,powerSave:Boolean,
        preview:Boolean,sameSource:Boolean,solid:Boolean,still:Boolean,speed:Int,prepared:Boolean):HomeAction{
        val eligible=(preview||sameSource&&!solid&&!still&&speed>0)&&ready&&interactive&&!powerSave
        return when{
            eligible&&visible->HomeAction.PLAY
            eligible&&!preview&&prepared->HomeAction.RETAIN_PAUSED
            else->HomeAction.RELEASE
        }
    }
    fun cropScale(width:Int,height:Int,videoWidth:Int,videoHeight:Int):Pair<Float,Float>{
        require(width>0&&height>0&&videoWidth>0&&videoHeight>0)
        val scale=max(width.toFloat()/videoWidth,height.toFloat()/videoHeight)
        return scale*videoWidth/width to scale*videoHeight/height
    }
}

// A crop belongs to the current decoder and Surface geometry. Avoid redundant
// native TextureView transform calls; reset on producer or Surface replacement.
internal class VideoCropState{
    private var width=0
    private var height=0
    private var videoWidth=0
    private var videoHeight=0
    fun update(w:Int,h:Int,vw:Int,vh:Int):Pair<Float,Float>?{
        if(w<=0||h<=0||vw<=0||vh<=0)return null
        if(w==width&&h==height&&vw==videoWidth&&vh==videoHeight)return null
        val result=VideoPolicy.cropScale(w,h,vw,vh)
        width=w;height=h;videoWidth=vw;videoHeight=vh
        return result
    }
    fun reset(){width=0;height=0;videoWidth=0;videoHeight=0}
}
