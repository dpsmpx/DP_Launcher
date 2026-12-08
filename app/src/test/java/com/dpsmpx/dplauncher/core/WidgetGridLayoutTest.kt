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
    @Test fun geometryChangesNeverRepositionOrConsumeAllAppSpace(){
        val tiles=listOf(tile(1,12))
        assertNotNull(WidgetGridLayout.plan(288,metrics,96,320,emptySet(),tiles))
        assertNull(WidgetGridLayout.plan(144,GridMetrics(3,4,48,0),96,320,emptySet(),tiles))
        assertNull(plan(emptySet(),tile(1,0,false),tile(2,12,false),tile(3,24,false),tile(4,36,false)))
        assertTrue(plan(emptySet())!!.isEmpty())
    }
}
