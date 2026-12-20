// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class DesktopWidgetPlannerTest{
    private fun planner(workspace:Workspace=Workspace(),fixed:Boolean=true,o:Orientation=Orientation.PORTRAIT)=
        DesktopWidgetPlanner(workspace,o,fixed,48,96,320)
    private fun tile(id:Int,anchor:Int?=null)=WidgetTile(id,true,80,96,96,anchor)
    @Test fun anchoredAndShelfWidgetsShareOneViewportWithoutMovingEntries(){
        val workspace=Workspace()
        val before=workspace.snapshot()
        val result=planner(workspace).desktop(288,384,listOf(tile(1,12),tile(2)))
        assertEquals(listOf(WidgetGridCell(1,12,3,2)),result.grid)
        assertEquals(listOf(WidgetRow(listOf(WidgetCell(2,1)),96)),result.shelf)
        assertEquals(GridMetrics(6,6,48,0),result.metrics)
        assertSame(before,workspace.snapshot())
    }
    @Test fun hiddenRootEntryStillReservesItsSlot(){
        val workspace=Workspace()
        workspace.showNew=false
        val result=planner(workspace).desktop(288,384,listOf(tile(1,0)))
        assertTrue(result.grid.isEmpty())
        assertEquals(setOf(1),result.ids())
        assertEquals(0,workspace.get(Workspace.NEW)!!.portrait)
    }
    @Test fun distantAnchorOnlyFitsLogicalScrollWorkspace(){
        val fixed=planner().desktop(288,384,listOf(tile(1,600)))
        val scrolling=planner(fixed=false)
        val result=scrolling.desktop(288,384,listOf(tile(1,600)))
        assertTrue(fixed.grid.isEmpty())
        assertEquals(listOf(WidgetGridCell(1,600,3,2)),result.grid)
        assertEquals(GridMetrics(6,8,48,0),result.metrics)
        assertTrue(scrolling.panelMetrics(result).capacity>Workspace.MAX_SLOT)
        assertEquals(fixed.metrics,planner().panelMetrics(fixed))
    }
    @Test fun orientationSpecificOccupiedSlotsAreNotInterchangeable(){
        val workspace=Workspace()
        val entries=workspace.snapshot()+Entry("app:example",Kind.APP,"Example",Workspace.ROOT,12,18)
        assertTrue(workspace.restore(entries,true))
        val portrait=planner(workspace).desktop(288,384,listOf(tile(1,12)))
        val landscape=planner(workspace,o=Orientation.LANDSCAPE).desktop(288,384,listOf(tile(1,12)))
        assertTrue(portrait.grid.isEmpty())
        // Landscape's occupied slot 18 intersects the second row of anchor 12.
        assertTrue(landscape.grid.isEmpty())
        val other=planner(workspace,o=Orientation.LANDSCAPE).desktop(288,384,listOf(tile(1,9)))
        assertEquals(9,other.grid.single().anchor)
    }
    @Test fun explicitEditCannotSilentlyDropAnotherWidget(){
        val p=planner()
        val before=p.desktop(288,384,listOf(tile(1,12),tile(2,15)))
        val after=p.desktop(288,384,listOf(tile(1,12)))
        assertEquals(setOf(1,2),before.ids())
        assertFalse(p.changeAllowed(before,after,setOf(1,2),1))
        assertTrue(p.changeAllowed(before,before,setOf(1,2),1))
    }

    @Test fun anchorEnumerationMatchesExhaustiveReferenceWithHiddenEntriesAndPanels(){
        val workspace=Workspace()
        val entries=workspace.snapshot()+listOf(
            Entry("app:occupied",Kind.APP,"Occupied",Workspace.ROOT,6,9),
            Entry("folder:panel",Kind.FOLDER,"Panel",Workspace.ROOT,24,30,
                portraitPanel=FolderPanel(2,2),landscapePanel=FolderPanel(2,2)))
        assertTrue(workspace.restore(entries,true))
        workspace.showNew=false
        val before=workspace.snapshot()
        for(o in Orientation.values())for(fixed in listOf(false,true)){
            val p=planner(workspace,fixed,o)
            for(tiles in listOf(listOf(tile(1)),listOf(tile(1,12),tile(2,15)),listOf(tile(1),tile(2,15)))){
                val baseline=p.desktop(288,384,tiles)
                val expectedIds=tiles.map{it.id}.toSet()
                val expected=(0 until 48).mapNotNull{slot->
                    val plan=p.desktop(288,384,tiles.map{if(it.id==1)it.copy(anchor=slot)else it})
                    val cell=plan.grid.firstOrNull{it.id==1&&it.anchor==slot} ?: return@mapNotNull null
                    if(!p.changeAllowed(baseline,plan,expectedIds,1))return@mapNotNull null
                    WidgetAnchorChoice(cell,plan.metrics.columns)
                }
                assertEquals(expected,p.anchors(288,384,tiles,1))
            }
        }
        assertSame(before,workspace.snapshot())
    }
    @Test fun reusedPlannerReadsFreshWorkspaceAfterMutation(){
        val workspace=Workspace()
        val p=planner(workspace,false)
        val tiles=listOf(tile(1))
        assertTrue(p.anchors(288,384,tiles,1).any{it.cell.anchor==12})
        assertTrue(workspace.restore(workspace.snapshot()+Entry("app:new",Kind.APP,"New",Workspace.ROOT,12,12),true))
        assertFalse(p.anchors(288,384,tiles,1).any{it.cell.anchor==12})
        assertTrue(p.desktop(288,384,listOf(tile(1,12))).grid.isEmpty())
    }
    @Test fun enumerationPreservesInputOrderAndTileInstances(){
        val p=planner(fixed=false)
        val a=tile(1,12);val b=tile(2,15)
        val tiles=mutableListOf(a,b)
        assertTrue(p.anchors(288,384,tiles,1).isNotEmpty())
        assertEquals(listOf(a,b),tiles)
        assertSame(a,tiles[0]);assertSame(b,tiles[1])
    }
    @Test fun emptyWidgetLayoutPreservesRemainderAndDoesNotMaskFolderPanels(){
        val w=Workspace()
        val panel=Entry("folder:x",Kind.FOLDER,"Panel",Workspace.ROOT,1,1,portraitPanel=FolderPanel(2,2))
        assertTrue(w.restore(w.snapshot()+panel,true))
        val before=w.snapshot()
        for(fixed in listOf(false,true))for(o in Orientation.values()){
            val p=planner(w,fixed,o)
            val layout=p.desktop(288,401,emptyList())
            assertEquals(GridMetrics(6,8,48,17),layout.metrics)
            assertTrue(layout.grid.isEmpty()&&layout.shelf.isEmpty())
            assertEquals(if(o==Orientation.PORTRAIT)listOf(panel.id) else emptyList(),
                p.panelPlan(layout).expanded.map{it.id})
            assertEquals(WorkspaceGeometry.measure(1,-5,48),p.desktop(1,-5,emptyList()).metrics)
        }
        assertSame(before,w.snapshot())
    }
}
