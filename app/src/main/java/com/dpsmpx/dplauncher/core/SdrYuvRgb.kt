// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** Tables preserve the original SDR conversion's arithmetic order and rounding.
 * One instance per active color standard/range, not per pixel or frame.
 */
internal class SdrYuvRgb(val standard:Int,val full:Boolean){
    private val kr=when(standard){1->.2126;6->.2627;else->.299}
    private val kb=when(standard){1->.0722;6->.0593;else->.114}
    private val kg=1-kr-kb
    private fun chroma(i:Int)=(i-128)*(if(full)1.0 else 255.0/224.0)
    private val luma=DoubleArray(256){i->if(full)i.toDouble() else (i-16)*255.0/219.0}
    private val red=DoubleArray(256){i->2*(1-kr)*chroma(i)}
    private val greenU=DoubleArray(256){i->2*kb*(1-kb)/kg*chroma(i)}
    private val greenV=DoubleArray(256){i->2*kr*(1-kr)/kg*chroma(i)}
    private val blue=DoubleArray(256){i->2*(1-kb)*chroma(i)}
    private fun channel(value:Double)=kotlin.math.round(value).toInt().coerceIn(0,255)
    fun rgb(y:Int,u:Int,v:Int):Int{
        val yy=luma[y]
        val r=channel(yy+red[v])
        val g=channel(yy-greenU[u]-greenV[v])
        val b=channel(yy+blue[u])
        return 0xff000000.toInt() or (r shl 16) or (g shl 8) or b
    }
}
