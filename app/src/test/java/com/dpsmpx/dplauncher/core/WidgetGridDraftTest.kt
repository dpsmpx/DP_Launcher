// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test
class WidgetGridDraftTest{
    private val metrics=GridMetrics(6,8,48,0)
    private val rect=WidgetGridCell(1,13,3,2)
    @Test fun moveClampsWithoutWrapping(){
        assertEquals(0,WidgetGridDraft.move(rect,metrics,-100,-100).anchor)
        assertEquals(39,WidgetGridDraft.move(rect,metrics,100,100).anchor)
        assertEquals(20,WidgetGridDraft.move(rect,metrics,1,1).anchor)
        assertEquals(13,rect.anchor)
    }
    @Test fun resizeHonorsProviderAxesAndGridEdges(){
        assertEquals(rect,WidgetGridDraft.resize(rect,metrics,2,2,false,false))
        assertEquals(rect.copy(columns=5),WidgetGridDraft.resize(rect,metrics,100,4,true,false))
        assertEquals(rect.copy(rows=6),WidgetGridDraft.resize(rect,metrics,2,100,false,true))
        assertEquals(rect.copy(columns=1,rows=1),WidgetGridDraft.resize(rect,metrics,-100,-100,true,true))
    }
    @Test fun explicitSpanAndHeightBounds(){
        val tile=WidgetTile(1,true,80,96,96,13,2)
        assertEquals(2,WidgetGridLayout.plan(288,metrics,96,320,emptySet(),listOf(tile))!!.single().columns)
        assertNull(WidgetGridLayout.plan(288,metrics,96,320,emptySet(),listOf(tile.copy(gridSpan=6))))
        assertNull(WidgetGridLayout.plan(288,metrics,96,320,setOf(14),listOf(tile)))
        assertEquals(144,WidgetGridDraft.heightDp(3,48))
        assertNull(WidgetGridDraft.heightDp(1,48));assertNull(WidgetGridDraft.heightDp(7,48))
    }
}
