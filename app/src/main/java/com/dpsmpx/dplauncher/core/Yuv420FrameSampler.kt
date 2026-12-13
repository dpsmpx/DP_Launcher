// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import java.nio.ByteBuffer

/** Nearest-neighbor sampling of an 8-bit YUV_420_888 crop.
 * Absolute reads preserve the codec buffers' positions. The caller owns their lifetime.
 */
internal object Yuv420FrameSampler{
    class Plane(private val buffer:ByteBuffer,private val rowStride:Int,private val pixelStride:Int){
        private val base=buffer.position()
        init{require(rowStride>0&&pixelStride>0)}
        fun validate(x:Int,y:Int){
            require(x>=0&&y>=0)
            val last=base.toLong()+y.toLong()*rowStride+x.toLong()*pixelStride
            require(last>=base&&last<buffer.limit())
        }
        fun column(x:Int)=x*pixelStride
        fun row(y:Int)=base+y*rowStride
        fun sample(row:Int,column:Int)=buffer.get(row+column).toInt() and 255
    }
    fun render(yPlane:Plane,uPlane:Plane,vPlane:Plane,left:Int,top:Int,w:Int,h:Int,
        outW:Int,outH:Int,pixels:IntArray,colors:SdrYuvRgb,checkpoint:()->Unit){
        require(left>=0&&top>=0&&w>0&&h>0&&w.toLong()*h<=ShortVideoPolicy.MAX_INPUT_PIXELS)
        require(outW>0&&outH>0&&outW<=w&&outH<=h&&outW.toLong()*outH<=ShortVideoPolicy.MAX_PIXELS)
        require(pixels.size==outW*outH)
        require(left.toLong()+w<=Int.MAX_VALUE&&top.toLong()+h<=Int.MAX_VALUE)
        val maxX=left+((outW-1L)*w/outW).toInt()
        val maxY=top+((outH-1L)*h/outH).toInt()
        yPlane.validate(maxX,maxY);uPlane.validate(maxX/2,maxY/2);vPlane.validate(maxX/2,maxY/2)
        // Horizontal coordinate scaling is invariant across all rows.
        val yc=IntArray(outW)
        val uc=IntArray(outW)
        val vc=IntArray(outW)
        for(x in 0 until outW){
            val sx=left+(x.toLong()*w/outW).toInt()
            yc[x]=yPlane.column(sx);uc[x]=uPlane.column(sx/2);vc[x]=vPlane.column(sx/2)
        }
        for(y in 0 until outH){
            checkpoint()
            val sy=top+(y.toLong()*h/outH).toInt()
            val yr=yPlane.row(sy);val ur=uPlane.row(sy/2);val vr=vPlane.row(sy/2)
            val offset=y*outW
            for(x in 0 until outW){
                pixels[offset+x]=colors.rgb(yPlane.sample(yr,yc[x]),uPlane.sample(ur,uc[x]),vPlane.sample(vr,vc[x]))
            }
        }
    }
}
