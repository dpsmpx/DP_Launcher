// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.ceil

/** Geometry in dp; reduce the entire model for short landscape windows. */
internal data class CarouselLayout(val scale:Float,val top:Float,val modelWidth:Float,val modelHeight:Float,val gap:Float){
    companion object{
        fun fit(width:Float,height:Float):CarouselLayout?{
            if(!width.isFinite()||!height.isFinite()||width<80f||height<64f)return null
            val scale=minOf(1f,height/180f,width/180f)
            val h=height-82f*scale
            val w=minOf(width*0.56f,h*0.78f,232f*scale)
            return CarouselLayout(scale,10f*scale,w,h,w*0.68f)
        }
        fun drawOrder(position:Float,selected:Int,count:Int):List<Int>{
            if(count<=0||!position.isFinite()||selected !in 0 until count)return emptyList()
            val p=position.coerceIn(0f,(count-1).toFloat())
            val from=floor(p-2.5f).toInt().coerceAtLeast(0)
            val to=ceil(p+2.5f).toInt().coerceAtMost(count-1)
            return (from..to).filter{it!=selected}.sortedWith(compareByDescending<Int>{abs(it-p)}.thenBy{it})+selected
        }
    }
}
