// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.ScrollView
import com.dpsmpx.dplauncher.core.WidgetGridCell
import com.dpsmpx.dplauncher.core.WidgetScrollWindow

/**
 * Only used for a desktop containing inline widgets. ScrollView handles nested
 * touches/fling/accessibility; the content materializes viewport icons on demand.
 * Widget host views are bounded by the existing four-binding limit and retained
 * for the life of this render, avoiding re-creation while a provider is touched.
 */
internal class WidgetScrollGrid(context:Context,private val columns:Int,private val rows:Int,
    private val rowHeight:Int,widgets:List<Pair<WidgetGridCell,View>>,
    private val cellType:(Int)->Int,private val makeCell:(Int,View?)->View,
    private val beforeRecycle:()->Unit):ScrollView(context){
    private val pool=mutableMapOf<Int,java.util.ArrayDeque<View>>()
    private var pooled=0
    private val poolLimit=64
    internal fun pooledCount()=pooled
    /** Discard only detached recycled cells. The visible grid, provider
     * views, scroll position and current window are not touched. */
    fun releasePool(){pool.clear();pooled=0}
    override fun onDetachedFromWindow(){releasePool();super.onDetachedFromWindow()}
    private val content=object:ViewGroup(context){
        override fun onMeasure(widthMeasureSpec:Int,heightMeasureSpec:Int){
            val w=MeasureSpec.getSize(widthMeasureSpec)
            setMeasuredDimension(w,rows*rowHeight)
            for(i in 0 until childCount){
                val child=getChildAt(i)
                val rect=rectangles.getValue(child)
                val x0=rect.anchor%columns*w/columns
                val x1=(rect.anchor%columns+rect.columns)*w/columns
                child.measure(MeasureSpec.makeMeasureSpec(x1-x0,MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(rect.rows*rowHeight,MeasureSpec.EXACTLY))
            }
        }
        override fun onLayout(changed:Boolean,l:Int,t:Int,r:Int,b:Int){
            for(i in 0 until childCount){
                val child=getChildAt(i);val rect=rectangles.getValue(child)
                val x0=rect.anchor%columns*width/columns
                val x1=(rect.anchor%columns+rect.columns)*width/columns
                val y=rect.anchor/columns*rowHeight
                child.layout(x0,y,x1,y+rect.rows*rowHeight)
            }
        }
    }
    private val rectangles=mutableMapOf<View,WidgetGridCell>()
    private val cells=linkedMapOf<Int,View>()
    private val covered=widgets.flatMap{it.first.slots(columns)}.toHashSet()
    private var lastWindow=IntRange.EMPTY
    init{
        isFillViewport=false;isVerticalScrollBarEnabled=false
        content.clipChildren=true
        for((rect,view) in widgets){
            rectangles[view]=rect;content.addView(view)
        }
        addView(content,LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT))
    }
    fun cell(slot:Int)=cells[slot]
    fun visibleCells():Map<Int,View> = cells
    private fun sync(){
        val range=WidgetScrollWindow.visibleSlots(columns,rows,rowHeight,scrollY,height-paddingTop-paddingBottom)
        if(range==lastWindow)return
        beforeRecycle()
        lastWindow=range
        val iterator=cells.iterator()
        while(iterator.hasNext()){
            val (slot,view)=iterator.next()
            if(slot !in range){
                content.removeView(view);rectangles.remove(view);iterator.remove()
                view.clearFocus();view.isPressed=false;view.isSelected=false
                if(pooled<poolLimit){
                    pool.getOrPut(cellType(slot)){java.util.ArrayDeque()}.addLast(view)
                    pooled++
                }
            }
        }
        for(slot in range){
            if(slot in covered||slot in cells)continue
            val type=cellType(slot)
            val queue=pool[type]
            val recycled=queue?.pollFirst()
            if(recycled!=null)pooled--
            if(queue?.isEmpty()==true)pool.remove(type)
            val view=makeCell(slot,recycled)
            rectangles[view]=WidgetGridCell(-1,slot,1,1)
            cells[slot]=view;content.addView(view)
        }
        content.requestLayout()
    }
    override fun onSizeChanged(w:Int,h:Int,oldw:Int,oldh:Int){
        super.onSizeChanged(w,h,oldw,oldh);post{sync()}
    }
    override fun onScrollChanged(l:Int,t:Int,oldl:Int,oldt:Int){
        super.onScrollChanged(l,t,oldl,oldt);sync()
    }
}
