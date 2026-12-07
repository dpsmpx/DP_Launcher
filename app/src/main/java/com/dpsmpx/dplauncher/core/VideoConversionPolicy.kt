// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import kotlin.math.*

data class VideoConversionOptions(val scale:Int=100,val fps:Int=30,val bitrateKbps:Int=4000,val crop:Boolean=true){
    init{require(scale in listOf(50,75,100));require(fps in listOf(10,15,20,24,25,30,50,60));require(bitrateKbps in listOf(500,1000,2000,4000,8000,12000))}
    fun dimensions(screenWidth:Int,screenHeight:Int):Pair<Int,Int>{
        require(screenWidth>=2&&screenHeight>=2)
        val factor=minOf(scale/100.0,VideoPolicy.MAX_SIDE.toDouble()/max(screenWidth,screenHeight),
            sqrt(VideoPolicy.MAX_PIXELS.toDouble()/(screenWidth.toDouble()*screenHeight)))
        return ((screenWidth*factor).toInt()/2*2).coerceAtLeast(2) to ((screenHeight*factor).toInt()/2*2).coerceAtLeast(2)
    }
    fun estimateBytes(durationMs:Long):Long{
        require(durationMs in 1..VideoPolicy.MAX_SOURCE_DURATION_MS)
        return durationMs*bitrateKbps/8L
    }
}
data class VideoClip(val startMs:Long,val endMs:Long){
    val durationMs get()=endMs-startMs
    fun validate(sourceDurationMs:Long){
        require(sourceDurationMs in 1..VideoPolicy.MAX_SOURCE_DURATION_MS)
        require(startMs>=0&&endMs>startMs&&endMs<=sourceDurationMs)
        require(durationMs<=VideoPolicy.MAX_DURATION_US/1000L)
    }
}
