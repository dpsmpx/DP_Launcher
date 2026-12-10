// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** A gesture edits only a temporary cell rectangle. Persistence is a separate action. */
object WidgetGridDraft{
    fun resizeAllowed(initial:WidgetGridCell,next:WidgetGridCell,horizontal:Boolean,vertical:Boolean)=
        initial.id==next.id&&(horizontal||initial.columns==next.columns)&&(vertical||initial.rows==next.rows)
    fun move(rect:WidgetGridCell,metrics:GridMetrics,dx:Int,dy:Int):WidgetGridCell{
        require(metrics.columns>=rect.columns&&metrics.rows>=rect.rows)
        val x=(rect.anchor%metrics.columns+dx).coerceIn(0,metrics.columns-rect.columns)
        val y=(rect.anchor/metrics.columns+dy).coerceIn(0,metrics.rows-rect.rows)
        return rect.copy(anchor=y*metrics.columns+x)
    }
    fun resize(rect:WidgetGridCell,metrics:GridMetrics,dx:Int,dy:Int,horizontal:Boolean,vertical:Boolean):WidgetGridCell{
        val maxWidth=metrics.columns-rect.anchor%metrics.columns
        val maxHeight=metrics.rows-rect.anchor/metrics.columns
        return rect.copy(columns=if(horizontal)(rect.columns+dx).coerceIn(1,maxWidth)else rect.columns,
            rows=if(vertical)(rect.rows+dy).coerceIn(1,maxHeight)else rect.rows)
    }
    fun resizeEdge(rect:WidgetGridCell,metrics:GridMetrics,edge:GridEdge,delta:Int):WidgetGridCell{
        val next=RectangleDraft.resize(rect.rectangle(),metrics,edge,delta)
        return rect.copy(anchor=next.anchor,columns=next.columns,rows=next.rows)
    }
    fun heightDp(rows:Int,cellDp:Int):Int?{
        val height=rows.toLong()*cellDp
        return height.takeIf{it in 96L..320L}?.toInt()
    }
}
