// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** Pure draft conversion. Never overwrites the other orientation or materializes
 * implicit defaults when the rectangle did not actually resize. */
internal object WidgetPlacementDraft{
    fun preview(metrics:GridMetrics,initial:WidgetGridCell,fixed:Boolean):GridMetrics?{
        if(metrics.columns<=0||metrics.rows<=0||initial.anchor<0||initial.columns<=0||initial.rows<=0||
            initial.columns>metrics.columns||initial.anchor%metrics.columns+initial.columns>metrics.columns)return null
        val visible=if(fixed)metrics else metrics.copy(
            rows=maxOf(metrics.rows,initial.anchor/metrics.columns+initial.rows+1).coerceAtMost(40),remainder=0)
        return visible.takeIf{initial.anchor/visible.columns+initial.rows<=visible.rows}
    }
    fun record(record:WidgetRecord,orientation:Orientation,cellDp:Int,initial:WidgetGridCell,
        next:WidgetGridCell,horizontal:Boolean,vertical:Boolean):WidgetRecord?{
        if(initial.id!=record.id||next.anchor !in 0..Workspace.MAX_SLOT||next.columns !in 1..100||next.rows<=0||
            !WidgetGridDraft.resizeAllowed(initial,next,horizontal,vertical))return null
        val height=if(next.rows==initial.rows){
            if(orientation==Orientation.PORTRAIT)record.portraitHeight else record.landscapeHeight
        }else WidgetGridDraft.heightDp(next.rows,cellDp) ?: return null
        return record.at(orientation,next.anchor).withHeight(orientation,height)
            .withSpan(orientation,if(next.columns==initial.columns)record.span(orientation)else next.columns)
            .takeIf{it.valid()}
    }
}
internal data class WidgetAnchorChoice(val cell:WidgetGridCell,val gridColumns:Int)
