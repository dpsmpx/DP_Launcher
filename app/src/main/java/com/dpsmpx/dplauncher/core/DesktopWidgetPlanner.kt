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
    private fun lastVisibleSlot()=workspace.children(Workspace.ROOT,orientation).lastOrNull()?.slot(orientation) ?: -1
    private fun occupiedSlots()=workspace.children(Workspace.ROOT,orientation,visibleOnly=false).mapTo(hashSetOf()){it.slot(orientation)}
    private fun fitsRoot(metrics:GridMetrics,lastVisible:Int)=metrics.capacity>0&&lastVisible<metrics.capacity
    private fun shelfPlan(w:Int,h:Int,tiles:List<WidgetTile>,lastVisible:Int):List<WidgetRow>{
        if(tiles.isEmpty())return emptyList()
        val metrics=WorkspaceGeometry.measure(w,h,cellPx)
        val requiredRows=if(fixed&&fitsRoot(metrics,lastVisible))
            lastVisible.coerceAtLeast(0)/metrics.columns+1 else 1
        val budget=minOf(h/2,h-requiredRows*cellPx)
        return WidgetShelfLayout.plan(w,budget,floorPx,ceilingPx,tiles)
    }
    fun desktop(w:Int,h:Int,tiles:List<WidgetTile>):WidgetDesktopLayout=
        if(tiles.isEmpty())WidgetDesktopLayout(emptyList(),emptyList(),WorkspaceGeometry.measure(w,h,cellPx))
        else desktop(w,h,tiles,lastVisibleSlot(),null)
    private fun desktop(w:Int,h:Int,tiles:List<WidgetTile>,lastVisible:Int,
        occupiedSnapshot:Set<Int>?):WidgetDesktopLayout{
        fun withShelf(rows:List<WidgetRow>)=WorkspaceGeometry.measure(w,h-rows.sumOf{it.height},cellPx)
        val anchored=tiles.filter{it.anchor!=null}
        if(anchored.isNotEmpty()){
            val shelf=shelfPlan(w,h,tiles.filter{it.anchor==null},lastVisible)
            val metrics=withShelf(shelf)
            val occupied=occupiedSnapshot ?: occupiedSlots()
            if(fixed&&fitsRoot(metrics,lastVisible)){
                val grid=WidgetGridLayout.plan(w,metrics,floorPx,ceilingPx,occupied,anchored)
                if(grid!=null)return WidgetDesktopLayout(shelf,grid,metrics)
            }else if(!fixed){
                // Validate against logical scroll workspace; keep viewport metrics.
                val grid=WidgetGridLayout.plan(w,logical(metrics),floorPx,ceilingPx,occupied,anchored)
                if(grid!=null)return WidgetDesktopLayout(shelf,grid,metrics)
            }
        }
        // Preserve stored anchors and application slots on geometry changes.
        val shelf=shelfPlan(w,h,tiles,lastVisible)
        return WidgetDesktopLayout(shelf,emptyList(),withShelf(shelf))
    }
    /** Enumerate only actual accepted anchors, with one baseline and ID set.
     * Each plan still uses the full placement and panel-protection policy. */
    fun anchors(w:Int,h:Int,tiles:List<WidgetTile>,id:Int):List<WidgetAnchorChoice>{
        if(tiles.count{it.id==id}!=1)return emptyList()
        // One synchronous enumeration: never retain workspace state across calls.
        val lastVisible=lastVisibleSlot()
        val occupied=occupiedSlots()
        val baseline=desktop(w,h,tiles,lastVisible,occupied)
        val expected=tiles.map{it.id}.toSet()
        val capacity=WorkspaceGeometry.measure(w,h,cellPx).capacity.coerceAtMost(Workspace.MAX_SLOT+1)
        val protectsPanels=workspace.snapshot().any{it.parent==Workspace.ROOT&&it.panel(orientation)!=null}
        val baselinePanels by lazy(LazyThreadSafetyMode.NONE){panelPlan(baseline).expanded}
        val targetIndex=tiles.indexOfFirst{it.id==id}
        val target=tiles[targetIndex]
        val candidates=tiles.toMutableList()
        return (0 until capacity).mapNotNull{slot->
            if(slot in occupied)return@mapNotNull null
            candidates[targetIndex]=target.copy(anchor=slot)
            val plan=desktop(w,h,candidates,lastVisible,occupied)
            val placed=plan.grid.firstOrNull{it.id==id&&it.anchor==slot} ?: return@mapNotNull null
            if(!WidgetPlacementPolicy.accept(baseline,plan,expected,id))return@mapNotNull null
            if(protectsPanels&&!panelPlan(plan).expanded.containsAll(baselinePanels))return@mapNotNull null
            WidgetAnchorChoice(placed,plan.metrics.columns)
        }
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
