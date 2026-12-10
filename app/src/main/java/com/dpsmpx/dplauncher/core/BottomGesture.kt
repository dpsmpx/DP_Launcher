// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import kotlin.math.abs
import kotlin.math.roundToInt

internal enum class BottomPhase { IDLE, HOME, RECENTS, CAROUSEL, OPEN, CANCEL }
internal data class BottomFeedback(val phase:BottomPhase,val offset:Int=0)
internal data class BottomZones(val home:Boolean,val recents:Boolean,val carousel:Boolean)

/** A single pointer owns the gesture. All coordinates in dp; no action before UP. */
internal class BottomGesture(
    private val homeDistance:Float=44f, private val recentsDistance:Float=44f,
    private val carouselDistance:Float=44f, private val holdMs:Long=300,
    private val step:Float=52f
){
    init{require(listOf(homeDistance,recentsDistance,carouselDistance,step).all{it.isFinite()&&it>0}&&holdMs>0)}
    private var active=false
    private var zones=BottomZones(false,false,false)
    private var x0=0f
    private var y0=0f
    private var x=0f
    private var y=0f
    private var time=0L
    private var holdSince:Long?=null
    private var anchorX=0f
    private var anchorY=0f
    private var recents=false
    private var lifted=false
    private var carousel=false
    private var carouselY=0f
    private var offset=0
    private var phase=BottomPhase.IDLE
    fun down(px:Float,py:Float,now:Long,allowed:BottomZones){
        cancel()
        if(!px.isFinite()||!py.isFinite()||now<0)return
        active=true;zones=allowed;x0=px;y0=py;x=px;y=py;time=now
    }
    fun cancel(){active=false;holdSince=null;recents=false;lifted=false;carousel=false;offset=0;phase=BottomPhase.IDLE}
    fun current()=BottomFeedback(phase,offset)
    fun tick(now:Long):BottomFeedback=move(x,y,now)
    fun move(px:Float,py:Float,now:Long):BottomFeedback{
        if(!active)return current()
        if(!px.isFinite()||!py.isFinite()||now<time){cancel();return current()}
        x=px;y=py;time=now
        val up=y0-y;val dx=x-x0
        if(carousel){
            val vertical=y-carouselY
            // Freeze the selection while confirming or cancelling vertically.
            if(abs(vertical)<24f)offset=((abs(dx)-32f)/step).roundToInt().coerceIn(0,49)
            phase=when{vertical>=28f->BottomPhase.OPEN;vertical<=-32f->BottomPhase.CANCEL;else->BottomPhase.CAROUSEL}
            return current()
        }
        // Capture the initial upward stroke; horizontal movement after lift is intentional.
        if(zones.carousel&&up>=carouselDistance&&up>=abs(dx)*0.85f)lifted=true
        if(lifted&&zones.carousel&&abs(dx)>=32f&&up>=carouselDistance*0.55f){
            carousel=true;carouselY=y;offset=((abs(dx)-32f)/step).roundToInt().coerceIn(0,49)
            phase=BottomPhase.CAROUSEL;return current()
        }
        if(up<minOf(homeDistance,recentsDistance)*0.55f){
            recents=false;holdSince=null;lifted=false;phase=BottomPhase.IDLE;return current()
        }
        val qualifiesRecents=zones.recents&&up>=recentsDistance&&up>=abs(dx)*0.85f
        if(qualifiesRecents){
            if(holdSince==null||abs(x-anchorX)>14f||abs(y-anchorY)>14f){
                anchorX=x;anchorY=y;holdSince=now
            }
            if(holdSince?.let{now-it>=holdMs}==true)recents=true
        }else holdSince=null
        phase=when{
            recents&&qualifiesRecents->BottomPhase.RECENTS
            zones.home&&up>=homeDistance&&up>=abs(dx)*0.85f->BottomPhase.HOME
            else->BottomPhase.IDLE
        }
        return current()
    }
    fun up(px:Float,py:Float,now:Long):BottomFeedback{
        val state=move(px,py,now)
        val result=if(state.phase in listOf(BottomPhase.HOME,BottomPhase.RECENTS,BottomPhase.OPEN))state else BottomFeedback(BottomPhase.CANCEL)
        cancel();return result
    }
}
