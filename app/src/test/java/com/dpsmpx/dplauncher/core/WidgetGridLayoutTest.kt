// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test
class WidgetGridLayoutTest{
    private val metrics=GridMetrics(6,8,48,0)
    private fun tile(id:Int,slot:Int,half:Boolean=true,minWidth:Int=80,minHeight:Int=96)=
        WidgetTile(id,half,minWidth,minHeight,96,slot)
    private fun plan(occupied:Set<Int>,vararg tiles:WidgetTile)=
        WidgetGridLayout.plan(288,metrics,96,320,occupied,tiles.toList())
    @Test fun rectanglesKeepExactAnchorsAndDoNotTouchApps(){
        val result=plan(setOf(0,1,7),tile(1,12),tile(2,15))!!
        assertEquals(listOf(WidgetGridCell(1,12,3,2),WidgetGridCell(2,15,3,2)),result)
        assertEquals(listOf(12,13,14,18,19,20),result.first().slots(6))
        assertEquals(12,result.flatMap{it.slots(6)}.distinct().size)
    }
    @Test fun rejectsOccupiedHiddenSlotsAndOverlap(){
        assertNull(plan(setOf(19),tile(1,12)))
        assertNull(plan(emptySet(),tile(1,12),tile(2,13)))
        assertNull(plan(emptySet(),tile(1,12),tile(1,24)))
    }
    @Test fun rejectsOverflowAndExpandsToProviderMinimum(){
        assertNull(plan(emptySet(),tile(1,4)))
        assertNull(plan(emptySet(),tile(1,42)))
        assertNull(plan(emptySet(),tile(1,1,false)))
        assertNull(plan(emptySet(),tile(1,0,minWidth=289)))
        assertNull(plan(emptySet(),tile(1,0,minHeight=321)))
        assertEquals(4,plan(emptySet(),tile(1,0,minWidth=170))!!.single().columns)
        assertEquals(3,plan(emptySet(),tile(1,0,minHeight=120))!!.single().rows)
    }
    @Test fun explicitEditsPreserveUntouchedRectanglesAndVisibleBindings(){
        val first=WidgetGridCell(1,12,3,2)
        val second=WidgetGridCell(2,15,3,2)
        val before=WidgetDesktopLayout(emptyList(),listOf(first,second),metrics)
        val moved=before.copy(grid=listOf(first.copy(anchor=24),second))
        assertTrue(WidgetPlacementPolicy.accept(before,moved,setOf(1,2),1))
        assertFalse(WidgetPlacementPolicy.accept(before,moved,setOf(1,2)))
        assertFalse(WidgetPlacementPolicy.accept(before,moved.copy(grid=listOf(first.copy(anchor=24),second.copy(anchor=27))),setOf(1,2),1))
        val shelf=WidgetRow(listOf(WidgetCell(1,2)),96)
        val unpinned=before.copy(shelf=listOf(shelf),grid=listOf(second))
        assertTrue(WidgetPlacementPolicy.accept(before,unpinned,setOf(1,2),1,requireShelf=true))
        assertFalse(WidgetPlacementPolicy.accept(before,unpinned,setOf(1,2),1))
        assertFalse(WidgetPlacementPolicy.accept(before,unpinned.copy(grid=emptyList()),setOf(1),1,requireShelf=true))
        assertFalse(WidgetPlacementPolicy.accept(before,unpinned.copy(shelf=listOf(shelf,WidgetRow(listOf(WidgetCell(2,2)),96)),grid=emptyList()),setOf(1,2),1,requireShelf=true))
        val added=before.copy(shelf=listOf(WidgetRow(listOf(WidgetCell(3,2)),96)))
        assertTrue(WidgetPlacementPolicy.accept(before,added,setOf(1,2,3)))
        assertFalse(WidgetPlacementPolicy.accept(before,added.copy(grid=listOf(first)),setOf(1,3)))
    }
    @Test fun resizePermissionRecheckedAgainstLiveProvider(){
        val initial=WidgetGridCell(1,12,3,2)
        assertTrue(WidgetGridDraft.resizeAllowed(initial,initial.copy(anchor=18),false,false))
        assertFalse(WidgetGridDraft.resizeAllowed(initial,initial.copy(columns=4),false,true))
        assertFalse(WidgetGridDraft.resizeAllowed(initial,initial.copy(rows=3),true,false))
        assertTrue(WidgetGridDraft.resizeAllowed(initial,initial.copy(columns=4,rows=3),true,true))
        assertFalse(WidgetGridDraft.resizeAllowed(initial,initial.copy(id=2),true,true))
    }
    @Test fun geometryChangesNeverRepositionOrConsumeAllAppSpace(){
        val tiles=listOf(tile(1,12))
        assertNotNull(WidgetGridLayout.plan(288,metrics,96,320,emptySet(),tiles))
        assertNull(WidgetGridLayout.plan(144,GridMetrics(3,4,48,0),96,320,emptySet(),tiles))
        assertNull(plan(emptySet(),tile(1,0,false),tile(2,12,false),tile(3,24,false),tile(4,36,false)))
        assertTrue(plan(emptySet())!!.isEmpty())
    }

    @Test fun directRectangleTraversalMatchesSlotReferenceAcrossBoundaries(){
        val m=GridMetrics(6,8,48,0)
        val patterns=listOf(emptySet(),setOf(0,7,18,47), (0 until 48 step 3).toSet())
        for(anchor in -1..48)for(columns in 0..7)for(rows in 0..9){
            val r=GridRectangle(anchor,columns,rows)
            for(occupied in patterns){
                val expected=r.fits(m)&&r.slots(m.columns).none{it in occupied}
                assertEquals(expected,r.free(m,occupied))
                if(expected){
                    val result=occupied.toMutableSet()
                    r.reserve(m.columns,result)
                    assertEquals(occupied+r.slots(m.columns),result)
                }
            }
        }
    }
    @Test fun logicalLastSlotCannotBeExceededAndReservationsStayLocal(){
        val m=GridMetrics(6,1667,48,0)
        val last=GridRectangle(Workspace.MAX_SLOT,1,1)
        assertTrue(last.free(m,emptySet()))
        assertFalse(last.copy(columns=2).free(m,emptySet()))
        assertFalse(last.copy(rows=2).free(m,emptySet()))
        val occupied=mutableSetOf(0,1,7)
        val before=occupied.toSet()
        assertNotNull(WidgetGridLayout.plan(288,metrics,96,320,occupied,listOf(tile(1,12))))
        assertNull(WidgetGridLayout.plan(288,metrics,96,320,occupied,listOf(tile(1,12),tile(2,13))))
        assertEquals(before,occupied)
    }
    @Test fun idsPreserveShelfThenGridOrderAndDeduplicate(){
        val layout=WidgetDesktopLayout(listOf(WidgetRow(listOf(WidgetCell(3,1),WidgetCell(2,1)),96)),
            listOf(WidgetGridCell(2,12,3,2),WidgetGridCell(1,15,3,2)),metrics)
        assertEquals(listOf(3,2,1),layout.ids().toList())
    }
}
