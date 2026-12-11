// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import kotlin.math.abs

internal enum class NavEdge { LEFT, RIGHT, BOTTOM }
internal enum class NavAction { BACK, HOME, RECENTS }

/** Coordinates are in dp, elapsed times monotonic. Never fires before release. */
internal class NavGesture(private val edge:NavEdge, private val threshold:Float=44f, private val holdMs:Long=300L) {
    init{require(threshold.isFinite()&&threshold>0f&&holdMs>0)}
    private var active=false
    private var backArmed=false
    private var lastTime:Long?=null
    private var x0=0f
    private var y0=0f
    private var anchorX=0f
    private var anchorY=0f
    private var stableSince:Long?=null
    fun down(x:Float,y:Float){
        cancel()
        if(!x.isFinite()||!y.isFinite())return
        active=true;x0=x;y0=y
    }
    fun cancel(){active=false;backArmed=false;stableSince=null;lastTime=null}
    /** Same state for the visual hint and release. Vertical movement never disarms Back. */
    fun backReady()=active&&edge!=NavEdge.BOTTOM&&backArmed
    private fun primary(x:Float,y:Float)=when(edge){
        NavEdge.LEFT->x-x0
        NavEdge.RIGHT->x0-x
        NavEdge.BOTTOM->y0-y
    }
    private fun cross(x:Float,y:Float)=if(edge==NavEdge.BOTTOM)abs(x-x0) else abs(y-y0)
    private fun qualifies(x:Float,y:Float):Boolean{
        val p=primary(x,y)
        return p>=threshold && (edge==NavEdge.BOTTOM||p>=cross(x,y)*1.4f)
    }
    fun move(x:Float,y:Float,now:Long){
        if(!active)return
        if(!x.isFinite()||!y.isFinite()||now<0||lastTime?.let{now<it}==true){cancel();return}
        lastTime=now
        if(edge!=NavEdge.BOTTOM){
            val inward=primary(x,y)
            // Hysteresis: arm at the configured distance, disarm only after
            // returning close to the starting edge. Ignore Y completely.
            backArmed=if(backArmed)inward>threshold*0.5f else inward>=threshold
            return
        }
        if(!qualifies(x,y)){stableSince=null;return}
        if(stableSince==null||abs(x-anchorX)>10f||abs(y-anchorY)>10f){
            anchorX=x;anchorY=y;stableSince=now
        }
    }
    fun up(x:Float,y:Float,now:Long):NavAction?{
        if(!active)return null
        move(x,y,now)
        if(!active)return null
        val result=if(edge!=NavEdge.BOTTOM){if(backReady())NavAction.BACK else null}
            else if(!qualifies(x,y))null
            else if(stableSince?.let{now-it>=holdMs}==true)NavAction.RECENTS else NavAction.HOME
        cancel()
        return result
    }
}
