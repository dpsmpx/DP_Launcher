// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** Exact limited-range BT.601 conversion. Two passes are faster on measured API26/35. */
internal object SdrI420{
    fun convert(pixels:IntArray,w:Int,h:Int,target:ByteArray){
        require(w>=2&&h>=2&&w%2==0&&h%2==0&&w.toLong()*h<=ShortVideoPolicy.MAX_PIXELS)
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
