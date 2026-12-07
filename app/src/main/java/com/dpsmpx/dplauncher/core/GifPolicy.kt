// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import java.io.InputStream

data class GifInfo(val width:Int,val height:Int,val frames:Int)
object GifPolicy{
    const val MAX_BYTES=4*1024*1024
    const val MAX_SIDE=1024
    const val MAX_FRAMES=120
    const val MAX_FRAME_PIXELS=24_000_000L
    fun read(input:InputStream):ByteArray{
        val out=java.io.ByteArrayOutputStream()
        val buffer=ByteArray(8192)
        while(true){
            check(!Thread.currentThread().isInterrupted)
            val n=input.read(buffer)
            if(n<0)break
            require(n>0&&out.size()+n<=MAX_BYTES)
            out.write(buffer,0,n)
        }
        return out.toByteArray()
    }
    /** Validate container structure and decoded-work budget before the native decoder sees it. */
    fun inspect(bytes:ByteArray):GifInfo{
        require(bytes.size in 14..MAX_BYTES)
        val header=String(bytes,0,6,Charsets.US_ASCII)
        require(header=="GIF87a"||header=="GIF89a")
        var pos=6
        fun byte():Int{require(pos<bytes.size);return bytes[pos++].toInt() and 255}
        fun word():Int{val lo=byte();return lo or (byte() shl 8)}
        fun skip(n:Int){require(n>=0&&n<=bytes.size-pos);pos+=n}
        fun table(flags:Int){if(flags and 128!=0)skip(3*(2 shl (flags and 7)))}
        fun blocks(){while(true){val n=byte();if(n==0)return;skip(n)}}
        val w=word();val h=word()
        require(w in 1..MAX_SIDE&&h in 1..MAX_SIDE)
        val flags=byte();skip(2);table(flags)
        var frames=0
        while(true){
            when(byte()){
                0x3b->{require(frames>0&&pos==bytes.size);return GifInfo(w,h,frames)}
                0x21->{byte();blocks()}
                0x2c->{
                    val x=word();val y=word();val fw=word();val fh=word()
                    require(fw>0&&fh>0&&x+fw<=w&&y+fh<=h)
                    table(byte())
                    require(byte() in 2..8)
                    blocks();frames++
                    require(frames<=MAX_FRAMES&&w.toLong()*h*frames<=MAX_FRAME_PIXELS)
                }
                else->throw IllegalArgumentException("Invalid GIF block")
            }
        }
    }
    fun time(elapsed:Long,duration:Int,speed:Int):Int{
        if(duration<=0||speed<=0)return 0
        val cycle=duration.toLong()*100
        return (((elapsed.coerceAtLeast(0)%cycle)*speed.coerceIn(0,200)/100)%duration).toInt()
    }
}
