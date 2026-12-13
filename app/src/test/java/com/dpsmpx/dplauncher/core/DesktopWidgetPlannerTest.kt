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
}
