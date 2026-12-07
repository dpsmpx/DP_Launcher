// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

data class GridMetrics(val columns:Int,val rows:Int,val rowHeight:Int,val remainder:Int){
    val capacity:Int get()=columns*rows
    fun count(lastExclusive:Int,fixed:Boolean):Int{
        if(fixed)return capacity
        val occupiedRows=(lastExclusive.coerceAtLeast(0)+columns-1)/columns
        return maxOf(rows,occupiedRows+1)*columns
    }
    fun heightAt(slot:Int):Int=rowHeight+if(slot/columns==rows-1)remainder else 0
}
object WorkspaceGeometry{
    fun measure(width:Int,height:Int,cell:Int):GridMetrics{
        require(cell>0)
        val rows=(height/cell).coerceAtLeast(1)
        return GridMetrics((width/cell).coerceAtLeast(1),rows,cell,(height-rows*cell).coerceAtLeast(0))
    }
    fun edge(base:Int,gesture:Int,extra:Int,automatic:Boolean):Int =
        if(automatic)maxOf(base,gesture+extra) else maxOf(base,extra)
    fun searchSwipe(onDesktop:Boolean,top:Boolean,empty:Boolean,dx:Float,dy:Float,threshold:Float):Boolean=
        onDesktop&&(top||empty)&&dy>=threshold&&dy>kotlin.math.abs(dx)*1.5f
}
