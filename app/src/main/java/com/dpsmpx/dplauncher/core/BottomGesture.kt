// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import kotlin.math.abs
import kotlin.math.roundToInt

internal enum class BottomPhase { IDLE, HOME, RECENTS, CAROUSEL, OPEN, CANCEL }
internal data class BottomFeedback(val phase:BottomPhase,val offset:Int=0,val position:Float=offset.toFloat(),val direction:Int=1,
    val releasePhase:BottomPhase=phase)
internal data class BottomZones(val home:Boolean,val recents:Boolean,val carousel:Boolean)

/** A single pointer owns the gesture. All coordinates in dp; no action before UP.
 * Carousel presentation is independent of the normal Home/Recents decision. */
internal class BottomGesture(
    private val homeDistance:Float=44f, private val recentsDistance:Float=44f,
    private val carouselDistance:Float=44f, private val holdMs:Long=300,
    private val step:Float=52f
){
    init{require(listOf(homeDistance,recentsDistance,carouselDistance,step).all{it.isFinite()&&it>0}&&holdMs>0)}
    private val fling=NavigationHomeFling(homeDistance)
    private var active=false
    private var zones=BottomZones(false,false,false)
    private var y0=0f
    private var x=0f
    private var y=0f
    private var time=0L
    private var holdSince:Long?=null
    private var holdSample=0L
    private var anchorX=0f
    private var anchorY=0f
    private var lifted=false
    private var carousel=false
    private var open=false
    private var scroll=0f
    private var scrollLimit=11f
    private var direction=1f
    private var lateralX=0f
    private var lateralY=0f
    private var minY=0f
    private var maxY=0f
    private var offset=0
    private var normal=BottomPhase.IDLE
    fun down(px:Float,py:Float,now:Long,allowed:BottomZones,quickHome:Boolean=false,sampleTime:Long=now){
        cancel()
        if(!px.isFinite()||!py.isFinite()||now<0)return
        fling.begin(px,py,sampleTime,quickHome&&allowed.home)
        active=true;zones=allowed;y0=py;x=px;y=py;time=now;scrollLimit=11f
    }
    fun cancel(){
        active=false;holdSince=null;lifted=false;carousel=false;open=false
        offset=0;scroll=0f;direction=1f;normal=BottomPhase.IDLE
    }
    fun current():BottomFeedback{
        val phase=if(open)BottomPhase.OPEN else if(carousel)BottomPhase.CAROUSEL else normal
        return BottomFeedback(phase,offset,scroll,direction.toInt(),if(open)BottomPhase.OPEN else normal)
    }
    fun setCardCount(count:Int){
        scrollLimit=(count.coerceIn(0,12)-1).coerceAtLeast(0).toFloat()
        scroll=scroll.coerceIn(0f,scrollLimit);offset=scroll.roundToInt()
    }
    fun tick(now:Long):BottomFeedback=update(x,y,now)
    fun move(px:Float,py:Float,now:Long,sampleTime:Long=now):BottomFeedback{
        fling.sample(px,py,sampleTime)
        return update(px,py,now,sampleTime)
    }
    private fun update(px:Float,py:Float,now:Long,sampleTime:Long?=null):BottomFeedback{
        if(!active)return current()
        if(!px.isFinite()||!py.isFinite()||now<time){cancel();return current()}
        val previousX=x;val previousY=y
        x=px;y=py;time=now
        val up=y0-y

        // Horizontal displacement does not invalidate either upward action.
        // Motion beyond the hold tolerance restarts the stationary timer.
        val qualifiesRecents=zones.recents&&up>=recentsDistance
        if(qualifiesRecents){
            if(holdSince==null||abs(x-anchorX)>14f||abs(y-anchorY)>14f){
                anchorX=x;anchorY=y;holdSince=now;holdSample=sampleTime ?: now
            }
        }else holdSince=null
        // Preview ticks use the dispatch clock. For actual input, including
        // a delayed UP, count only the time the finger was stationary.
        val held = if (sampleTime != null) sampleTime >= holdSample && sampleTime - holdSample >= holdMs
            else holdSince?.let { now-it >= holdMs } == true
        normal=when{
            qualifiesRecents&&held->BottomPhase.RECENTS
            zones.home&&up>=homeDistance->BottomPhase.HOME
            else->BottomPhase.IDLE
        }

        // First lift, then lateral movement. A tiny dp tolerance rejects
        // stationary sensor jitter; no large horizontal activation threshold.
        if(!lifted&&zones.carousel&&up>=carouselDistance){
            lifted=true;lateralX=previousX;lateralY=y
        }
        if(!carousel){
            if(up<carouselDistance*0.55f)lifted=false
            if(lifted&&abs(x-lateralX)>=2f){
                val horizontal=x-lateralX
                carousel=true;direction=if(horizontal>=0f)1f else -1f
                scroll=(abs(horizontal)/step).coerceIn(0f,scrollLimit);offset=scroll.roundToInt()
                lateralX=x;lateralY=y;minY=y;maxY=y
            }
            return current()
        }
        val horizontal=x-lateralX
        val vertical=y-lateralY
        // A new deliberate lateral stroke changes the selection and clears
        // confirmation. Pure vertical strokes never change the selected card.
        val lateralThreshold=if(open)12f else 2f
        if(abs(horizontal)>=lateralThreshold&&abs(horizontal)>=abs(vertical)*1.25f){
            scroll=(scroll+horizontal*direction/step).coerceIn(0f,scrollLimit)
            offset=scroll.roundToInt()
            lateralX=x;lateralY=y;minY=y;maxY=y;open=false
            return current()
        }
        if(abs(y-previousY)>abs(x-previousX)){lateralX=x;lateralY=y}
        minY=minOf(minY,y);maxY=maxOf(maxY,y)
        // Confirmation requires a distinct downward stroke after carousel entry,
        // at any height. Upward reversal cancels confirmation, not Home/Recents.
        if(!open&&y-minY>=24f&&abs(y-lateralY)<=24f){
            open=true;maxY=y;lateralX=x;lateralY=y
        }else if(open&&maxY-y>=28f&&abs(y-lateralY)<=28f){
            open=false;minY=y;maxY=y;lateralX=x;lateralY=y
        }
        return current()
    }
    fun up(px:Float,py:Float,now:Long,sampleTime:Long=now):BottomFeedback{
        val state=update(px,py,now,sampleTime)
        val fast=active&&!carousel&&state.phase==BottomPhase.IDLE&&fling.sample(px,py,sampleTime)
        val result=when(state.releasePhase){
            BottomPhase.IDLE->if(fast)BottomFeedback(BottomPhase.HOME) else BottomFeedback(BottomPhase.CANCEL)
            BottomPhase.HOME,BottomPhase.RECENTS,BottomPhase.OPEN->state.copy(phase=state.releasePhase)
            else->BottomFeedback(BottomPhase.CANCEL)
        }
        cancel();return result
    }
}
