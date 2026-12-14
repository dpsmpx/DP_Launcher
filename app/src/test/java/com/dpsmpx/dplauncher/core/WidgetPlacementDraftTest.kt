// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class WidgetPlacementDraftTest{
    private val o=Orientation.PORTRAIT
    private val record=WidgetRecord(7,160,false,portraitSlot=0,landscapeSlot=9,landscapeHeight=192,landscapeSpan=2)
    private val initial=WidgetGridCell(7,0,2,3)
    @Test fun movePreservesImplicitDimensionsAndOtherOrientation(){
        val moved=WidgetPlacementDraft.record(record,o,48,initial,initial.copy(anchor=5),false,false)
        assertEquals(record.copy(portraitSlot=5),moved)
    }
    @Test fun resizingOnlyChangesSelectedOrientation(){
        val resized=WidgetPlacementDraft.record(record,o,48,initial,initial.copy(columns=3,rows=4),true,true)
        assertEquals(record.copy(portraitSpan=3,portraitHeight=192),resized)
    }
    @Test fun resizePermissionsAndIdentityAreEnforced(){
        assertNull(WidgetPlacementDraft.record(record,o,48,initial,initial.copy(columns=3),false,true))
        assertNull(WidgetPlacementDraft.record(record,o,48,initial,initial.copy(rows=4),true,false))
        assertNull(WidgetPlacementDraft.record(record,o,48,initial,initial.copy(id=8),true,true))
    }
    @Test fun invalidDimensionsAndAnchorsAreRejected(){
        for(rect in listOf(initial.copy(anchor=-1),initial.copy(anchor=Workspace.MAX_SLOT+1),
            initial.copy(columns=0),initial.copy(columns=101),initial.copy(rows=0),initial.copy(rows=9)))
            assertNull(WidgetPlacementDraft.record(record,o,48,initial,rect,true,true))
    }
    @Test fun fixedPreviewDoesNotGrow(){
        val metrics=GridMetrics(4,5,48,0)
        assertEquals(metrics,WidgetPlacementDraft.preview(metrics,initial,true))
        assertNull(WidgetPlacementDraft.preview(metrics,initial.copy(anchor=16),true))
    }
    @Test fun scrollingPreviewContainsRectangleButIsBounded(){
        val metrics=GridMetrics(4,5,48,0)
        assertEquals(9,WidgetPlacementDraft.preview(metrics,initial.copy(anchor=20),false)?.rows)
        assertNull(WidgetPlacementDraft.preview(metrics,initial.copy(anchor=156),false))
        assertNull(WidgetPlacementDraft.preview(metrics,initial.copy(anchor=3),false))
    }
    @Test fun missingOrAmbiguousAnchorTargetCannotBePlaced(){
        val planner=DesktopWidgetPlanner(Workspace(),o,false,48,96,320)
        val tile=WidgetTile(7,true,0,0,96)
        assertTrue(planner.anchors(240,480,listOf(tile),8).isEmpty())
        assertTrue(planner.anchors(240,480,listOf(tile,tile),7).isEmpty())
    }
    @Test fun enumeratedAnchorsMatchActualPlans(){
        val planner=DesktopWidgetPlanner(Workspace(),o,false,48,96,320)
        val tile=WidgetTile(7,true,0,0,96)
        val choices=planner.anchors(240,480,listOf(tile),7)
        assertTrue(choices.isNotEmpty())
        assertEquals(choices.map{it.cell.anchor}.distinct(),choices.map{it.cell.anchor})
        for(choice in choices){
            val plan=planner.desktop(240,480,listOf(tile.copy(anchor=choice.cell.anchor)))
            assertEquals(choice.cell,plan.grid.single())
            assertEquals(plan.metrics.columns,choice.gridColumns)
        }
    }
}
