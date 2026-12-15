// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** Shared grid geometry. No pixel sizes or Android types in the placement model. */
data class GridRectangle(val anchor:Int,val columns:Int,val rows:Int){
    fun slots(gridColumns:Int):List<Int> =
        (0 until rows).flatMap{y->(0 until columns).map{x->anchor+y*gridColumns+x}}
    fun fits(metrics:GridMetrics):Boolean{
        if(metrics.columns<=0||metrics.rows<=0||anchor !in 0..Workspace.MAX_SLOT||columns<=0||rows<=0)return false
        if(columns>metrics.columns-anchor%metrics.columns||rows>metrics.rows-anchor/metrics.columns)return false
        val last=anchor.toLong()+(rows.toLong()-1)*metrics.columns+columns-1
        return last<=Workspace.MAX_SLOT&&last<metrics.columns.toLong()*metrics.rows
    }
    fun free(metrics:GridMetrics,occupied:Set<Int>):Boolean{
        if(!fits(metrics))return false
        for(y in 0 until rows){
            val start=anchor+y*metrics.columns
            for(x in 0 until columns)if(start+x in occupied)return false
        }
        return true
    }
    /** Caller must first verify that this rectangle fits and is free. */
    internal fun reserve(gridColumns:Int,occupied:MutableSet<Int>){
        for(y in 0 until rows){
            val start=anchor+y*gridColumns
            for(x in 0 until columns)occupied.add(start+x)
        }
    }
}
enum class GridEdge { LEFT, TOP, RIGHT, BOTTOM }

/** Resize precisely one edge; the opposite edge stays fixed. Clamp to geometry. */
object RectangleDraft{
    fun resize(rect:GridRectangle,metrics:GridMetrics,edge:GridEdge,delta:Int):GridRectangle{
        require(rect.fits(metrics))
        val x=rect.anchor%metrics.columns
        val y=rect.anchor/metrics.columns
        val right=x+rect.columns
        val bottom=y+rect.rows
        fun shifted(v:Int,min:Int,max:Int)=(v.toLong()+delta).coerceIn(min.toLong(),max.toLong()).toInt()
        return when(edge){
            GridEdge.LEFT->{val next=shifted(x,0,right-1);rect.copy(anchor=y*metrics.columns+next,columns=right-next)}
            GridEdge.TOP->{val next=shifted(y,0,bottom-1);rect.copy(anchor=next*metrics.columns+x,rows=bottom-next)}
            GridEdge.RIGHT->rect.copy(columns=shifted(right,x+1,metrics.columns)-x)
            GridEdge.BOTTOM->rect.copy(rows=shifted(bottom,y+1,metrics.rows)-y)
        }
    }
}
