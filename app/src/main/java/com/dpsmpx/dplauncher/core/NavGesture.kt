// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import kotlin.math.abs

internal enum class NavEdge { LEFT, RIGHT, BOTTOM }
internal enum class NavAction { BACK, HOME, RECENTS }

/** Coordinates are in dp, elapsed times monotonic. Never fires before release. */
internal class NavGesture(private val edge:NavEdge, private val threshold:Float=44f, private val holdMs:Long=300L) {
    private var active=false
    private var x0=0f
    private var y0=0f
    private var anchorX=0f
    private var anchorY=0f
    private var stableSince:Long?=null
    fun down(x:Float,y:Float){
        active=true;x0=x;y0=y;stableSince=null
    }
    fun cancel(){active=false;stableSince=null}
    private fun primary(x:Float,y:Float)=when(edge){
        NavEdge.LEFT->x-x0
        NavEdge.RIGHT->x0-x
        NavEdge.BOTTOM->y0-y
    }
    private fun cross(x:Float,y:Float)=if(edge==NavEdge.BOTTOM)abs(x-x0) else abs(y-y0)
    private fun qualifies(x:Float,y:Float):Boolean{
        val p=primary(x,y)
        return p>=threshold && p>=cross(x,y)*1.4f
    }
    fun move(x:Float,y:Float,now:Long){
        if(!active||edge!=NavEdge.BOTTOM)return
        if(!qualifies(x,y)){stableSince=null;return}
        if(stableSince==null||abs(x-anchorX)>10f||abs(y-anchorY)>10f){
            anchorX=x;anchorY=y;stableSince=now
        }
    }
    fun up(x:Float,y:Float,now:Long):NavAction?{
        if(!active)return null
        move(x,y,now)
        val result=if(!qualifies(x,y))null else if(edge!=NavEdge.BOTTOM)NavAction.BACK
            else if(stableSince?.let{now-it>=holdMs}==true)NavAction.RECENTS else NavAction.HOME
        cancel()
        return result
    }
}
