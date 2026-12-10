// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import kotlin.math.abs
import kotlin.math.roundToInt

internal enum class BottomPhase { IDLE, HOME, RECENTS, CAROUSEL, OPEN, CANCEL }
internal data class BottomFeedback(val phase:BottomPhase,val offset:Int=0,val position:Float=offset.toFloat(),val direction:Int=1)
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
    private var scroll=0f
    private var scrollLimit=11f
    private var direction=1f
    private var lateralX=0f
    private var lateralY=0f
    private var minY=0f
    private var maxY=0f
    private var offset=0
    private var phase=BottomPhase.IDLE
    fun down(px:Float,py:Float,now:Long,allowed:BottomZones){
        cancel()
        if(!px.isFinite()||!py.isFinite()||now<0)return
        active=true;zones=allowed;x0=px;y0=py;x=px;y=py;time=now;scrollLimit=11f
    }
    fun cancel(){active=false;holdSince=null;recents=false;lifted=false;carousel=false;offset=0;scroll=0f;phase=BottomPhase.IDLE}
    fun current()=BottomFeedback(phase,offset,scroll,direction.toInt())
    fun setCardCount(count:Int){
        scrollLimit=(count.coerceIn(0,12)-1).coerceAtLeast(0).toFloat()
        scroll=scroll.coerceIn(0f,scrollLimit);offset=scroll.roundToInt()
    }
    fun tick(now:Long):BottomFeedback=move(x,y,now)
    fun move(px:Float,py:Float,now:Long):BottomFeedback{
        if(!active)return current()
        if(!px.isFinite()||!py.isFinite()||now<time){cancel();return current()}
        val previousX=x;val previousY=y
        x=px;y=py;time=now
        val up=y0-y;val dx=x-x0
        if(carousel){
            val horizontal=x-lateralX
            val vertical=y-lateralY
            // Relative lateral motion scrolls fractional cards; reset the vertical
            // origin on meaningful lateral movement, independent of screen height.
            val lateralThreshold=if(phase==BottomPhase.CAROUSEL)2f else 12f
            if(abs(horizontal)>=lateralThreshold&&abs(horizontal)>=abs(vertical)*1.25f){
                scroll=(scroll+horizontal*direction/step).coerceIn(0f,scrollLimit)
                offset=scroll.roundToInt()
                lateralX=x;lateralY=y;minY=y;maxY=y;phase=BottomPhase.CAROUSEL
                return current()
            }
            // Vertical strokes use the latest turning point, not the height at
            // carousel entry. Freeze selection until another deliberate lateral stroke.
            if(abs(y-previousY)>abs(x-previousX)){
                lateralX=x;lateralY=y
            }
            minY=minOf(minY,y);maxY=maxOf(maxY,y)
            if(phase!=BottomPhase.OPEN&&y-minY>=24f&&abs(y-lateralY)<=24f){
                phase=BottomPhase.OPEN;maxY=y;lateralX=x;lateralY=y
            }else if(phase!=BottomPhase.CANCEL&&maxY-y>=28f&&abs(y-lateralY)<=28f){
                phase=BottomPhase.CANCEL;minY=y;lateralX=x;lateralY=y
            }
            return current()
        }
        // Capture the initial upward stroke; horizontal movement after lift is intentional.
        if(zones.carousel&&up>=carouselDistance&&up>=abs(dx)*0.85f)lifted=true
        if(lifted&&zones.carousel&&abs(dx)>=32f&&up>=carouselDistance*0.55f){
            carousel=true;direction=if(dx>=0f)1f else -1f
            scroll=((abs(dx)-32f)/step).coerceIn(0f,scrollLimit);offset=scroll.roundToInt()
            lateralX=x;lateralY=y;minY=y;maxY=y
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
