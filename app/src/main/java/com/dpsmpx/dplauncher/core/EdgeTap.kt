// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** A short, single-pointer touch may be relayed once. Any excursion beyond slop
 * permanently disqualifies it, even if it ends at the starting coordinate. */
internal class EdgeTap(private val slop:Float,private val maxMs:Long=220){
    private var valid=false
    private var x0=0f
    private var y0=0f
    private var start=0L
    private var last=0L
    fun down(x:Float,y:Float,now:Long){
        valid=x.isFinite()&&y.isFinite()&&now>=0&&slop.isFinite()&&slop>0
        x0=x;y0=y;start=now;last=now
    }
    fun move(x:Float,y:Float,now:Long){
        if(!valid)return
        val dx=x-x0;val dy=y-y0
        if(!x.isFinite()||!y.isFinite()||now<last||now-start>maxMs||dx*dx+dy*dy>slop*slop)valid=false
        last=now
    }
    fun up(x:Float,y:Float,now:Long):Boolean{
        move(x,y,now)
        val result=valid;cancel();return result
    }
    fun cancel(){valid=false}
}
