// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** Exact limited-range BT.601 conversion. Process each 2x2 block once. */
internal object SdrI420{
    private fun luma(r:Int,g:Int,b:Int)=(((66*r+129*g+25*b+128) shr 8)+16).coerceIn(16,235).toByte()
    fun convert(pixels:IntArray,w:Int,h:Int,target:ByteArray){
        require(w>=2&&h>=2&&w%2==0&&h%2==0&&w.toLong()*h<=ShortVideoPolicy.MAX_PIXELS)
        val area=w*h
        require(pixels.size==area&&target.size==area*3/2)
        var chroma=0
        for(y in 0 until h step 2){
            for(x in 0 until w step 2){
                val a=y*w+x
                val b=a+w
                val p0=pixels[a];val p1=pixels[a+1];val p2=pixels[b];val p3=pixels[b+1]
                val r0=p0 ushr 16 and 255;val r1=p1 ushr 16 and 255;val r2=p2 ushr 16 and 255;val r3=p3 ushr 16 and 255
                val g0=p0 ushr 8 and 255;val g1=p1 ushr 8 and 255;val g2=p2 ushr 8 and 255;val g3=p3 ushr 8 and 255
                val b0=p0 and 255;val b1=p1 and 255;val b2=p2 and 255;val b3=p3 and 255
                target[a]=luma(r0,g0,b0);target[a+1]=luma(r1,g1,b1)
                target[b]=luma(r2,g2,b2);target[b+1]=luma(r3,g3,b3)
                val r=(r0+r1+r2+r3+2)/4
                val g=(g0+g1+g2+g3+2)/4
                val blue=(b0+b1+b2+b3+2)/4
                target[area+chroma]=(((-38*r-74*g+112*blue+128) shr 8)+128).coerceIn(16,240).toByte()
                target[area+area/4+chroma]=(((112*r-94*g-18*blue+128) shr 8)+128).coerceIn(16,240).toByte()
                chroma++
            }
        }
    }
}
