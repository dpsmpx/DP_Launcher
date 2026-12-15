// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import com.dpsmpx.dplauncher.core.GridMetrics
import com.dpsmpx.dplauncher.core.GridEdge
import com.dpsmpx.dplauncher.core.WidgetGridCell
import com.dpsmpx.dplauncher.core.WidgetGridDraft
import kotlin.math.roundToInt

internal data class WidgetInlineGeometry(val left:Float,val top:Float,val width:Float,
    val viewport:RectF,val metrics:GridMetrics){
    val cellWidth:Float get()=width/metrics.columns
    fun rect(cell:WidgetGridCell,out:RectF=RectF()):RectF{
        val x=left+cell.anchor%metrics.columns*cellWidth
        val row=cell.anchor/metrics.columns
        val y=top+row*metrics.rowHeight
        val extra=if(row+cell.rows==metrics.rows)metrics.remainder else 0
        out.set(x,y,x+cell.columns*cellWidth,y+cell.rows*metrics.rowHeight+extra)
        return out
    }
}

/** Transparent overlay over the actual desktop; does not forward touches to providers.
 * The caller alone may commit the draft after revalidation. */
internal class WidgetInlineEditorView(context:Context,initial:WidgetGridCell,
    private val horizontal:Boolean,private val vertical:Boolean,
    private val geometry:()->WidgetInlineGeometry?,private val scrollByPixels:(Int)->Unit,
    private val remove:(()->Unit)?=null,
    private val changed:(WidgetGridCell)->Boolean):View(context){
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    private val boxScratch=RectF()
    private val crossScratch=RectF()
    var draft=initial
        private set
    var valid=changed(initial)
        private set
    private var start:WidgetGridCell?=null
    private var pointer=-1
    private var x0=0f
    private var y0=0f
    private var top0=0f
    private var left0=0f
    private var gestureMetrics:GridMetrics?=null
    private var gestureWidth=0f
    private var resizing=false
    private var edge:GridEdge?=null
    private var removing=false
    private var scrolling=false
    private var lastY=0f
    private var scrollRemainder=0f
    init{
        isClickable=true
        contentDescription=context.getString(R.string.widget_inline_hint)
    }
    private val accessible=WidgetEditorAccessibility(this,{geometry()?.metrics},{draft},horizontal,vertical,{valid}){next->
        update(next)
        revealDraft()
    }
    private fun revealDraft(){
        val g=geometry() ?: return
        val box=g.rect(draft,boxScratch)
        val delta=when{
            box.top<g.viewport.top -> box.top-g.viewport.top
            box.bottom>g.viewport.bottom&&box.height()<=g.viewport.height() -> box.bottom-g.viewport.bottom
            else -> 0f
        }
        if(delta!=0f){scrollByPixels(delta.roundToInt());invalidate()}
    }
    private fun handle(g:WidgetInlineGeometry)=minOf(g.cellWidth*.7f,32*resources.displayMetrics.density)
    private fun edgeAt(g:WidgetInlineGeometry,box:RectF,x:Float,y:Float):GridEdge?{
        val size=handle(g)*.65f
        val across=horizontal&&y>=box.top&&y<=box.bottom
        val down=vertical&&x>=box.left&&x<=box.right
        val left=if(across)kotlin.math.abs(x-box.left) else Float.POSITIVE_INFINITY
        val right=if(across)kotlin.math.abs(x-box.right) else Float.POSITIVE_INFINITY
        val top=if(down)kotlin.math.abs(y-box.top) else Float.POSITIVE_INFINITY
        val bottom=if(down)kotlin.math.abs(y-box.bottom) else Float.POSITIVE_INFINITY
        val closest=minOf(minOf(left,right),minOf(top,bottom))
        if(closest>size||!closest.isFinite())return null
        // Preserve the original left/right/top/bottom tie order.
        return when(closest){left->GridEdge.LEFT;right->GridEdge.RIGHT;top->GridEdge.TOP;else->GridEdge.BOTTOM}
    }
    private fun cross(g:WidgetInlineGeometry,box:RectF):RectF{
        val size=minOf(handle(g),box.width()*.4f,box.height()*.4f)
        // Keep the right-edge delete control above the middle resize handle.
        crossScratch.set(box.right-size,box.top,box.right,box.top+size)
        return crossScratch
    }
    private fun update(next:WidgetGridCell){
        if(next==draft)return
        draft=next;valid=changed(next);accessible.changed()
        invalidate()
    }
    override fun onDraw(canvas:Canvas){
        super.onDraw(canvas)
        val g=geometry() ?: return
        val box=g.rect(draft,boxScratch)
        canvas.save()
        canvas.clipRect(g.viewport)
        paint.style=Paint.Style.FILL
        paint.color=if(valid)0x6652b7a7 else 0x99b54040.toInt()
        canvas.drawRect(box,paint)
        paint.style=Paint.Style.STROKE;paint.strokeWidth=3*resources.displayMetrics.density
        paint.color=if(valid)0xff6ce2d1.toInt()else 0xffff7676.toInt()
        canvas.drawRect(box,paint)
        paint.style=Paint.Style.FILL
        paint.color=Color.WHITE
        val size=handle(g)
        val half=size*.5f
        val thickness=maxOf(2f,3*resources.displayMetrics.density)
        if(horizontal){
            canvas.drawRoundRect(box.left,box.centerY()-half,box.left+thickness*2,box.centerY()+half,thickness,thickness,paint)
            canvas.drawRoundRect(box.right-thickness*2,box.centerY()-half,box.right,box.centerY()+half,thickness,thickness,paint)
        }
        if(vertical){
            canvas.drawRoundRect(box.centerX()-half,box.top,box.centerX()+half,box.top+thickness*2,thickness,thickness,paint)
            canvas.drawRoundRect(box.centerX()-half,box.bottom-thickness*2,box.centerX()+half,box.bottom,thickness,thickness,paint)
        }
        if(horizontal||vertical)canvas.drawRect(box.right-size,box.bottom-size,box.right,box.bottom,paint)
        if(remove!=null){
            val hit=cross(g,box)
            paint.color=0xffa63232.toInt();canvas.drawRoundRect(hit,thickness,thickness,paint)
            paint.color=Color.WHITE;paint.strokeWidth=thickness
            val inset=hit.width()*.27f
            canvas.drawLine(hit.left+inset,hit.top+inset,hit.right-inset,hit.bottom-inset,paint)
            canvas.drawLine(hit.right-inset,hit.top+inset,hit.left+inset,hit.bottom-inset,paint)
        }
        canvas.restore()
    }
    override fun performClick():Boolean{super.performClick();return true}
    override fun onTouchEvent(event:MotionEvent):Boolean{
        when(event.actionMasked){
            MotionEvent.ACTION_DOWN->{
                cancelGesture()
                val g=geometry() ?: return true
                if(!g.viewport.contains(event.x,event.y)||!g.width.isFinite()||g.width<=0f||
                    g.metrics.columns<=0||g.metrics.rowHeight<=0)return true
                pointer=event.getPointerId(0);x0=event.x;y0=event.y;lastY=y0;top0=g.top;left0=g.left
                gestureMetrics=g.metrics;gestureWidth=g.width
                val box=g.rect(draft,boxScratch)
                removing=remove!=null&&cross(g,box).contains(x0,y0)
                val size=handle(g)
                // Keep the existing diagonal corner grip; four individual edges
                // are independent handles and keep their opposite edge fixed.
                resizing=!removing&&box.contains(x0,y0)&&(horizontal||vertical)&&x0>=box.right-size&&y0>=box.bottom-size
                edge=if(removing||resizing)null else edgeAt(g,box,x0,y0)
                scrolling=!removing&&!box.contains(x0,y0)&&edge==null
                start=if(scrolling||removing)null else draft
            }
            MotionEvent.ACTION_MOVE,MotionEvent.ACTION_UP->{
                if(pointer<0)return true
                val g=geometry()
                val index=event.findPointerIndex(pointer)
                // Never reinterpret an in-flight draft in a different grid.
                if(g==null||index<0||g.metrics!=gestureMetrics||g.width!=gestureWidth){
                    cancelGesture();return true
                }
                val x=event.getX(index);val y=event.getY(index)
                if(removing){
                    if(event.actionMasked==MotionEvent.ACTION_UP){
                        val hit=cross(g,g.rect(draft,boxScratch))
                        val invoke=hit.contains(x,y)&&kotlin.math.abs(x-x0)<handle(g)&&kotlin.math.abs(y-y0)<handle(g)
                        cancelGesture()
                        if(invoke)remove?.invoke()
                    }
                    return true
                }
                if(scrolling){
                    val distance=lastY-y+scrollRemainder
                    val pixels=distance.roundToInt()
                    scrollRemainder=distance-pixels;lastY=y
                    if(pixels!=0){scrollByPixels(pixels);invalidate()}
                }else start?.let{original->
                    val dx=((x-x0+left0-g.left)/g.cellWidth).roundToInt()
                    val dy=((y-y0+top0-g.top)/g.metrics.rowHeight).roundToInt()
                    val active=edge
                    update(when{
                        resizing->WidgetGridDraft.resize(original,g.metrics,dx,dy,horizontal,vertical)
                        active!=null->WidgetGridDraft.resizeEdge(original,g.metrics,active,if(active==GridEdge.LEFT||active==GridEdge.RIGHT)dx else dy)
                        else->WidgetGridDraft.move(original,g.metrics,dx,dy)
                    })
                }
                if(event.actionMasked==MotionEvent.ACTION_UP){
                    if(x==x0&&y==y0)performClick()
                    resetGesture()
                }
            }
            MotionEvent.ACTION_CANCEL,MotionEvent.ACTION_POINTER_DOWN->cancelGesture()
        }
        return true
    }
    private fun cancelGesture(){
        val original=start
        resetGesture()
        original?.let(::update)
    }
    private fun resetGesture(){
        start=null;pointer=-1;scrolling=false;resizing=false;edge=null;removing=false
        gestureMetrics=null;gestureWidth=0f;scrollRemainder=0f
    }
    override fun onDetachedFromWindow(){
        cancelGesture()
        super.onDetachedFromWindow()
    }
}
