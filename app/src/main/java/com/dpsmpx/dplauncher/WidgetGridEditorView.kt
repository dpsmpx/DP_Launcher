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

/** Modal grid preview: gestures never mutate host records until the caller applies. */
internal class WidgetGridEditorView(context:Context,private val metrics:GridMetrics,
    private val occupied:Set<Int>,initial:WidgetGridCell,private val horizontal:Boolean,
    private val vertical:Boolean,private val validate:(WidgetGridCell)->Boolean):View(context){
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    private var draft=initial
    private var valid=validate(initial)
    fun isDraftValid()=valid
    private var start:WidgetGridCell?=null
    private var x0=0f
    private var y0=0f
    private var resizing=false
    private var pointer=-1
    var onValidityChanged:((Boolean)->Unit)?=null
    init{
        contentDescription=context.getString(R.string.widget_grid_edit_hint)
        isClickable=true
    }
    private val accessible=WidgetEditorAccessibility(this,{metrics},{draft},horizontal,vertical,{valid},::update)
    private fun unit()=minOf(width.toFloat()/metrics.columns,height.toFloat()/metrics.rows).coerceAtLeast(1f)
    private fun left()=(width-unit()*metrics.columns)/2
    private fun top()=(height-unit()*metrics.rows)/2
    private fun rect(cell:WidgetGridCell):RectF{
        val u=unit()
        val x=left()+cell.anchor%metrics.columns*u
        val y=top()+cell.anchor/metrics.columns*u
        return RectF(x,y,x+cell.columns*u,y+cell.rows*u)
    }
    private fun handleSize()=minOf(unit()*.65f,32*resources.displayMetrics.density)
    private fun update(next:WidgetGridCell){
        if(next==draft)return
        draft=next;valid=validate(next);onValidityChanged?.invoke(valid);accessible.changed();invalidate()
    }
    override fun onDraw(canvas:Canvas){
        super.onDraw(canvas)
        val u=unit()
        paint.style=Paint.Style.FILL
        paint.color=0xff203039.toInt()
        canvas.drawRect(left(),top(),left()+metrics.columns*u,top()+metrics.rows*u,paint)
        for(slot in 0 until metrics.capacity){
            val cell=rect(WidgetGridCell(-1,slot,1,1))
            if(slot in occupied){
                paint.color=0xff64748b.toInt()
                canvas.drawRect(cell.left+2,cell.top+2,cell.right-2,cell.bottom-2,paint)
            }
            paint.color=0xff94a3b8.toInt();paint.style=Paint.Style.STROKE;paint.strokeWidth=1f
            canvas.drawRect(cell,paint);paint.style=Paint.Style.FILL
        }
        val box=rect(draft)
        paint.color=if(valid)0xb52d8b80.toInt()else 0xc3b54040.toInt()
        canvas.drawRect(box,paint)
        paint.color=Color.WHITE;paint.style=Paint.Style.STROKE;paint.strokeWidth=3f
        canvas.drawRect(box,paint);paint.style=Paint.Style.FILL
        if(horizontal||vertical){
            val size=handleSize()
            canvas.drawRect(box.right-size,box.bottom-size,box.right,box.bottom,paint)
        }
    }
    override fun performClick():Boolean{super.performClick();return true}
    override fun onTouchEvent(event:MotionEvent):Boolean{
        when(event.actionMasked){
            MotionEvent.ACTION_DOWN->{
                cancelGesture()
                val box=rect(draft)
                if(!box.contains(event.x,event.y))return true
                start=draft;x0=event.x;y0=event.y;pointer=event.getPointerId(0)
                val size=handleSize()
                resizing=(horizontal||vertical)&&event.x>=box.right-size&&event.y>=box.bottom-size
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_MOVE,MotionEvent.ACTION_UP->{
                val original=start ?: return true
                val index=event.findPointerIndex(pointer)
                if(index<0){cancelGesture();return true}
                val dx=((event.getX(index)-x0)/unit()).roundToInt()
                val dy=((event.getY(index)-y0)/unit()).roundToInt()
                update(if(resizing)WidgetGridDraft.resize(original,metrics,dx,dy,horizontal,vertical)
                    else WidgetGridDraft.move(original,metrics,dx,dy))
                if(event.actionMasked==MotionEvent.ACTION_UP){
                    start=null;pointer=-1;parent?.requestDisallowInterceptTouchEvent(false)
                    if(dx==0&&dy==0)performClick()
                }
            }
            MotionEvent.ACTION_CANCEL,MotionEvent.ACTION_POINTER_DOWN->cancelGesture()
        }
        return true
    }
    private fun cancelGesture(){
        start?.let(::update);start=null;pointer=-1;resizing=false
        parent?.requestDisallowInterceptTouchEvent(false)
    }
    override fun onDetachedFromWindow(){
        cancelGesture()
        super.onDetachedFromWindow()
    }
}
