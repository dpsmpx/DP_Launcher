// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** Pure placement coordinator. No Android views, provider lifecycle or workspace mutations. */
internal class DesktopWidgetPlanner(
    private val workspace:Workspace,
    private val orientation:Orientation,
    private val fixed:Boolean,
    private val cellPx:Int,
    private val floorPx:Int,
    private val ceilingPx:Int
){
    private fun shelfPlan(w:Int,h:Int,tiles:List<WidgetTile>):List<WidgetRow>{
        if(tiles.isEmpty())return emptyList()
        val metrics=WorkspaceGeometry.measure(w,h,cellPx)
        val requiredRows=if(fixed&&workspace.fitsRoot(orientation,metrics.capacity)){
            val last=workspace.children(Workspace.ROOT,orientation).maxOfOrNull{it.slot(orientation)} ?: 0
            last/metrics.columns+1
        }else 1
        val budget=minOf(h/2,h-requiredRows*cellPx)
        return WidgetShelfLayout.plan(w,budget,floorPx,ceilingPx,tiles)
    }
    fun desktop(w:Int,h:Int,tiles:List<WidgetTile>):WidgetDesktopLayout{
        fun withShelf(rows:List<WidgetRow>)=WorkspaceGeometry.measure(w,h-rows.sumOf{it.height},cellPx)
        val anchored=tiles.filter{it.anchor!=null}
        if(anchored.isNotEmpty()){
            val shelf=shelfPlan(w,h,tiles.filter{it.anchor==null})
            val metrics=withShelf(shelf)
            val occupied=workspace.children(Workspace.ROOT,orientation,visibleOnly=false).mapTo(hashSetOf()){it.slot(orientation)}
            if(fixed&&workspace.fitsRoot(orientation,metrics.capacity)){
                val grid=WidgetGridLayout.plan(w,metrics,floorPx,ceilingPx,occupied,anchored)
                if(grid!=null)return WidgetDesktopLayout(shelf,grid,metrics)
            }else if(!fixed){
                // Validate against logical scroll workspace; keep viewport metrics.
                val grid=WidgetGridLayout.plan(w,logical(metrics),floorPx,ceilingPx,occupied,anchored)
                if(grid!=null)return WidgetDesktopLayout(shelf,grid,metrics)
            }
        }
        // Preserve stored anchors and application slots on geometry changes.
        val shelf=shelfPlan(w,h,tiles)
        return WidgetDesktopLayout(shelf,emptyList(),withShelf(shelf))
    }
    private fun logical(metrics:GridMetrics)=metrics.copy(rows=(Workspace.MAX_SLOT+metrics.columns)/metrics.columns,remainder=0)
    fun panelMetrics(layout:WidgetDesktopLayout):GridMetrics{
        val metrics=layout.metrics
        return if(fixed&&workspace.fitsRoot(orientation,metrics.capacity))metrics else logical(metrics)
    }
    fun panelPlan(layout:WidgetDesktopLayout):FolderPanelPlan=
        FolderPanelGeometry.plan(workspace.snapshot(),orientation,panelMetrics(layout),
            layout.grid.flatMap{it.slots(layout.metrics.columns)}.toSet(),
            if(workspace.showNew)emptySet() else setOf(Workspace.NEW))
    fun changeAllowed(before:WidgetDesktopLayout,after:WidgetDesktopLayout,expected:Set<Int>,
        editedId:Int?=null,requireShelf:Boolean=false):Boolean{
        if(!WidgetPlacementPolicy.accept(before,after,expected,editedId,requireShelf))return false
        if(workspace.snapshot().none{it.parent==Workspace.ROOT&&it.panel(orientation)!=null})return true
        return panelPlan(after).expanded.containsAll(panelPlan(before).expanded)
    }
}
