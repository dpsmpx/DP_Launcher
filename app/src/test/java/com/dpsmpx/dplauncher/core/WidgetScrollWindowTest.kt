// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test
class WidgetScrollWindowTest{
    @Test fun largeDesktopOnlyMaterializesViewportAndOverscan(){
        val rows=WidgetScrollWindow.rows(6,10,2000)
        assertEquals(335,rows)
        val top=WidgetScrollWindow.visibleSlots(6,rows,48,0,480)
        assertEquals(0,top.first);assertTrue(top.count()<=72)
        val end=WidgetScrollWindow.visibleSlots(6,rows,48,(rows-10)*48,480)
        assertEquals(rows*6-1,end.last);assertTrue(end.count()<=72)
        assertTrue(top.intersect(end).isEmpty())
    }
    @Test fun bottomRowOfWidgetDesktopDoesNotCreateScroll(){
        assertEquals(10,WidgetScrollWindow.rows(6,10,55))
        assertEquals(10,WidgetScrollWindow.rows(6,10,60))
        assertEquals(12,WidgetScrollWindow.rows(6,10,61))
    }
    @Test fun partialRowsAndSmallViewport(){
        assertEquals(6..29,WidgetScrollWindow.visibleSlots(6,10,48,96,60))
        assertTrue(WidgetScrollWindow.visibleSlots(6,10,48,0,0).isEmpty())
    }
    @Test fun widgetAtFarAnchorCannotOverflowWorkspaceLimit(){
        val metrics=GridMetrics(6,1667,48,0)
        val tile=WidgetTile(1,true,80,96,96,6000,2)
        assertEquals(6000,WidgetGridLayout.plan(288,metrics,96,320,emptySet(),listOf(tile))!!.single().anchor)
        assertNull(WidgetGridLayout.plan(288,metrics,96,320,emptySet(),listOf(tile.copy(anchor=9996))))
    }
}
