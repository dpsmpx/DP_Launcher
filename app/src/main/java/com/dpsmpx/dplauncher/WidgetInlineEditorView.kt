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
import com.dpsmpx.dplauncher.core.WidgetGridCell
import com.dpsmpx.dplauncher.core.WidgetGridDraft
import kotlin.math.roundToInt

internal data class WidgetInlineGeometry(val left:Float,val top:Float,val width:Float,
    val viewport:RectF,val metrics:GridMetrics){
    val cellWidth:Float get()=width/metrics.columns
    fun rect(cell:WidgetGridCell):RectF{
        val x=left+cell.anchor%metrics.columns*cellWidth
        val row=cell.anchor/metrics.columns
        val y=top+row*metrics.rowHeight
        val extra=if(row+cell.rows==metrics.rows)metrics.remainder else 0
        return RectF(x,y,x+cell.columns*cellWidth,y+cell.rows*metrics.rowHeight+extra)
    }
}

/** Transparent overlay over the actual desktop; does not forward touches to providers.
 * The caller alone may commit the draft after revalidation. */
internal class WidgetInlineEditorView(context:Context,initial:WidgetGridCell,
    private val horizontal:Boolean,private val vertical:Boolean,
    private val geometry:()->WidgetInlineGeometry?,private val scrollByPixels:(Int)->Unit,
    private val changed:(WidgetGridCell)->Boolean):View(context){
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    var draft=initial
        private set
    var valid=changed(initial)
        private set
    private var start:WidgetGridCell?=null
    private var pointer=-1
    private var x0=0f
    private var y0=0f
    private var top0=0f
    private var resizing=false
    private var scrolling=false
    private var lastY=0f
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
        val box=g.rect(draft)
        val delta=when{
            box.top<g.viewport.top -> box.top-g.viewport.top
            box.bottom>g.viewport.bottom&&box.height()<=g.viewport.height() -> box.bottom-g.viewport.bottom
            else -> 0f
        }
        if(delta!=0f){scrollByPixels(delta.roundToInt());invalidate()}
    }
    private fun handle(g:WidgetInlineGeometry)=minOf(g.cellWidth*.7f,32*resources.displayMetrics.density)
    private fun update(next:WidgetGridCell){
        if(next!=draft){draft=next;valid=changed(next);accessible.changed()}
        invalidate()
    }
    override fun onDraw(canvas:Canvas){
        super.onDraw(canvas)
        val g=geometry() ?: return
        val box=g.rect(draft)
        canvas.save()
        canvas.clipRect(g.viewport)
        paint.style=Paint.Style.FILL
        paint.color=if(valid)0x6652b7a7 else 0x99b54040.toInt()
        canvas.drawRect(box,paint)
        paint.style=Paint.Style.STROKE;paint.strokeWidth=3*resources.displayMetrics.density
        paint.color=if(valid)0xff6ce2d1.toInt()else 0xffff7676.toInt()
        canvas.drawRect(box,paint)
        paint.style=Paint.Style.FILL
        if(horizontal||vertical){
            paint.color=Color.WHITE
            val size=handle(g)
            canvas.drawRect(box.right-size,box.bottom-size,box.right,box.bottom,paint)
        }
        canvas.restore()
    }
    override fun performClick():Boolean{super.performClick();return true}
    override fun onTouchEvent(event:MotionEvent):Boolean{
        val g=geometry()
        when(event.actionMasked){
            MotionEvent.ACTION_DOWN->{
                cancelGesture()
                if(g==null||!g.viewport.contains(event.x,event.y))return true
                pointer=event.getPointerId(0);x0=event.x;y0=event.y;lastY=y0;top0=g.top
                val box=g.rect(draft)
                scrolling=!box.contains(x0,y0)
                start=if(scrolling)null else draft
                val size=handle(g)
                resizing=!scrolling&&(horizontal||vertical)&&x0>=box.right-size&&y0>=box.bottom-size
            }
            MotionEvent.ACTION_MOVE,MotionEvent.ACTION_UP->{
                val index=event.findPointerIndex(pointer)
                if(g==null||index<0){cancelGesture();return true}
                val x=event.getX(index);val y=event.getY(index)
                if(scrolling){
                    scrollByPixels((lastY-y).roundToInt());lastY=y;invalidate()
                }else start?.let{original->
                    val dx=((x-x0)/g.cellWidth).roundToInt()
                    val dy=((y-y0+top0-g.top)/g.metrics.rowHeight).roundToInt()
                    update(if(resizing)WidgetGridDraft.resize(original,g.metrics,dx,dy,horizontal,vertical)
                        else WidgetGridDraft.move(original,g.metrics,dx,dy))
                }
                if(event.actionMasked==MotionEvent.ACTION_UP){
                    if(x==x0&&y==y0)performClick()
                    start=null;pointer=-1;scrolling=false
                }
            }
            MotionEvent.ACTION_CANCEL,MotionEvent.ACTION_POINTER_DOWN->cancelGesture()
        }
        return true
    }
    private fun cancelGesture(){
        start?.let(::update);start=null;pointer=-1;scrolling=false;resizing=false
    }
    override fun onDetachedFromWindow(){
        cancelGesture()
        super.onDetachedFromWindow()
    }
}
