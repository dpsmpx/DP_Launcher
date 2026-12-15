// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

data class WidgetGridCell(val id:Int,val anchor:Int,val columns:Int,val rows:Int){
    fun rectangle()=GridRectangle(anchor,columns,rows)
    fun slots(gridColumns:Int):List<Int> = rectangle().slots(gridColumns)
}
data class WidgetDesktopLayout(val shelf:List<WidgetRow>,val grid:List<WidgetGridCell>,val metrics:GridMetrics){
    fun ids():Set<Int>{
        val ids=linkedSetOf<Int>()
        for(row in shelf)for(cell in row.cells)ids.add(cell.id)
        for(cell in grid)ids.add(cell.id)
        return ids
    }
}

/** Device-local widget rectangles must fit without moving even
 * hidden workspace entries. Failed placement leaves the stored anchor unchanged. */
object WidgetGridLayout{
    fun plan(width:Int,metrics:GridMetrics,floor:Int,ceiling:Int,occupied:Set<Int>,tiles:List<WidgetTile>):List<WidgetGridCell>?{
        if(tiles.isEmpty())return emptyList()
        if(width<=0||metrics.columns<=0||metrics.rows<=0||metrics.rowHeight<=0||floor<=0||ceiling<floor||
            metrics.capacity !in 1..(Workspace.MAX_SLOT+1+metrics.columns))return null
        val ids=hashSetOf<Int>()
        if(tiles.any{!ids.add(it.id)})return null
        val unit=width/metrics.columns
        if(unit<=0)return null
        fun ceilDiv(n:Int,d:Int)=(n.toLong()+d-1).div(d).toInt()
        val used=occupied.toMutableSet()
        val result=ArrayList<WidgetGridCell>(tiles.size)
        var usedArea=0
        for(tile in tiles){
            val anchor=tile.anchor ?: return null
            if(anchor !in 0..Workspace.MAX_SLOT||anchor>=metrics.capacity||tile.minWidth !in 0..width||tile.minHeight !in 0..ceiling)return null
            val requested=tile.gridSpan ?: if(tile.half)(metrics.columns+1)/2 else metrics.columns
            if(requested !in 1..metrics.columns)return null
            val span=maxOf(requested,ceilDiv(tile.minWidth,unit))
            val height=maxOf(floor,tile.minHeight,tile.preferred.coerceIn(floor,ceiling))
            val rows=ceilDiv(height,metrics.rowHeight)
            val cell=WidgetGridCell(tile.id,anchor,span,rows)
            val rectangle=cell.rectangle()
            if(!rectangle.free(metrics,used))return null
            usedArea+=span*rows
            if(usedArea>metrics.capacity-metrics.columns)return null
            rectangle.reserve(metrics.columns,used)
            result.add(cell)
        }
        return result
    }
}

/** Explicit edits must preserve all non-target grid rectangles. An intentional
 * unpin is the only edit allowed to remove its own existing grid rectangle. */
object WidgetPlacementPolicy{
    fun accept(before:WidgetDesktopLayout,after:WidgetDesktopLayout,expected:Set<Int>,
        editedId:Int?=null,requireShelf:Boolean=false):Boolean{
        val afterIds=after.ids()
        if(afterIds!=expected||!afterIds.containsAll(before.ids()))return false
        if(requireShelf&&(editedId==null||after.shelf.none{row->row.cells.any{it.id==editedId}}||
                after.grid.any{it.id==editedId}))return false
        return before.grid.all{old->
            if(old.id==editedId&&requireShelf)true
            else if(old.id==editedId)after.grid.any{it.id==old.id}
            else after.grid.any{it==old}
        }
    }
}
