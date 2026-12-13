// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import java.nio.ByteBuffer

/** Writes only active samples, preserving flexible plane padding and original positions.
 * Per-export scratch is bounded independently of frame dimensions.
 */
internal class I420InputWriter(private val w:Int,private val h:Int){
    init{require(w>=2&&h>=2&&w%2==0&&h%2==0&&w.toLong()*h<=ShortVideoPolicy.MAX_PIXELS)}
    private val area=w*h
    private val frameBytes=area*3/2
    private var interleaved:ByteArray?=null
    class Plane(val buffer:ByteBuffer,val rowStride:Int,val pixelStride:Int)
    private fun validate(plane:Plane,width:Int,height:Int){
        require(!plane.buffer.isReadOnly&&plane.rowStride>0&&plane.pixelStride>0)
        val span=(width-1L)*plane.pixelStride+1
        require(span<=plane.rowStride)
        val end=plane.buffer.position().toLong()+(height-1L)*plane.rowStride+span
        require(end<=plane.buffer.limit())
    }
    private fun copy(plane:Plane,source:ByteArray,offset:Int,width:Int,height:Int){
        val buffer=plane.buffer.duplicate()
        val base=buffer.position()
        for(row in 0 until height){
            val dest=base+row*plane.rowStride
            val start=offset+row*width
            if(plane.pixelStride==1){
                buffer.position(dest)
                buffer.put(source,start,width)
            }else{
                // Chroma planes may overlap in NV12/NV21 layouts. Do not copy padding.
                for(x in 0 until width)buffer.put(dest+x*plane.pixelStride,source[start+x])
            }
        }
    }
    fun flexible(source:ByteArray,y:Plane,u:Plane,v:Plane){
        require(source.size==frameBytes)
        // Validate every plane before writing even the first one.
        validate(y,w,h);validate(u,w/2,h/2);validate(v,w/2,h/2)
        copy(y,source,0,w,h)
        copy(u,source,area,w/2,h/2)
        copy(v,source,area+area/4,w/2,h/2)
    }
    fun packed(source:ByteArray,destination:ByteBuffer,planar:Boolean){
        require(source.size==frameBytes&&!destination.isReadOnly&&destination.remaining()>=frameBytes)
        if(planar){destination.put(source);return}
        destination.put(source,0,area)
        val scratch=interleaved ?: ByteArray(4096).also{interleaved=it}
        var index=0
        while(index<area/4){
            val count=minOf(scratch.size/2,area/4-index)
            for(i in 0 until count){
                scratch[i*2]=source[area+index+i]
                scratch[i*2+1]=source[area+area/4+index+i]
            }
            destination.put(scratch,0,count*2)
            index+=count
        }
    }
}
