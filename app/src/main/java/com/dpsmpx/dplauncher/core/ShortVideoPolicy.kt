// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** A deliberately bounded CPU fallback, not an unrestricted second transcoder. */
internal object ShortVideoPolicy{
    const val MAX_MS=60_000L
    const val MAX_PIXELS=1280*720
    const val MAX_INPUT_PIXELS=3840*2160
    const val MAX_FRAMES=1800
    const val MAX_SOURCE_SAMPLES=16_384
    fun eligible(size:Pair<Int,Int>,clip:VideoClip,fps:Int):Boolean=
        VideoConversionOptions.validDimensions(size)&&size.first.toLong()*size.second<=MAX_PIXELS&&
            clip.startMs>=0&&clip.durationMs in 1..MAX_MS&&fps in 1..30
    /** A disclosed compatibility retry preserves the clip, fit and orientation, not exact quality. */
    fun compatible(size:Pair<Int,Int>,options:VideoConversionOptions):Pair<Pair<Int,Int>,VideoConversionOptions>{
        require(VideoConversionOptions.validDimensions(size))
        val scale=minOf(1.0,kotlin.math.sqrt(MAX_PIXELS.toDouble()/(size.first.toLong()*size.second)))
        fun aligned(n:Int):Int{val scaled=(n*scale).toInt();return if(scaled>=16)scaled/16*16 else (scaled/2*2).coerceAtLeast(2)}
        val w=aligned(size.first)
        val h=aligned(size.second)
        return (w to h) to options.copy(fps=minOf(options.fps,20),bitrateKbps=minOf(options.bitrateKbps,2000))
    }
    fun timeoutMs(clip:VideoClip)=maxOf(90_000L,clip.durationMs*15).coerceAtMost(900_000L)
    /** Sort presentation timestamps (including B frames), never fabricate/interpolate a frame.
     * Grid bins select at most one existing source sample; output starts at the first chosen frame.
     */
    fun select(samples:List<Long>,clip:VideoClip,fps:Int):List<Long>{
        require(clip.startMs in 0..VideoPolicy.MAX_SOURCE_DURATION_MS&&clip.endMs<=VideoPolicy.MAX_SOURCE_DURATION_MS)
        require(clip.durationMs in 1..MAX_MS&&fps in 1..30&&samples.size<=MAX_SOURCE_SAMPLES)
        val start=clip.startMs*1000;val end=clip.endMs*1000
        val selected=ArrayList<Long>()
        var previous=-1L
        for(pts in samples.distinct().sorted()){
            if(pts<start||pts>=end)continue
            val bin=(pts-start)*fps/1_000_000L
            if(bin!=previous){selected.add(pts);previous=bin}
        }
        require(selected.isNotEmpty()&&selected.size<=MAX_FRAMES)
        return selected
    }
    /** Convert an actual decoded 8-bit SDR sample; supports common 601/709/2020 matrices. */
    fun yuvToRgb(y:Int,u:Int,v:Int,standard:Int,full:Boolean):Int{
        val yy=if(full)y.toDouble() else (y-16)*255.0/219.0
        val cb=(u-128)*(if(full)1.0 else 255.0/224.0)
        val cr=(v-128)*(if(full)1.0 else 255.0/224.0)
        val kr=when(standard){1->.2126;6->.2627;else->.299}
        val kb=when(standard){1->.0722;6->.0593;else->.114}
        val kg=1-kr-kb
        fun channel(value:Double)=kotlin.math.round(value).toInt().coerceIn(0,255)
        val r=channel(yy+2*(1-kr)*cr)
        val g=channel(yy-2*kb*(1-kb)/kg*cb-2*kr*(1-kr)/kg*cr)
        val b=channel(yy+2*(1-kb)*cb)
        return 0xff000000.toInt() or (r shl 16) or (g shl 8) or b
    }
    fun rgbToI420(pixels:IntArray,w:Int,h:Int,target:ByteArray){
        require(w>=2&&h>=2&&w%2==0&&h%2==0&&w.toLong()*h<=MAX_PIXELS)
        val area=w*h
        require(pixels.size==area&&target.size==area*3/2)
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
}
