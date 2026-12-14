// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class WidgetGridPreviewGeometryTest{
    @Test fun squareCellsFitAndCenterInWiderView(){
        val g=WidgetGridPreviewGeometry(800,600,GridMetrics(4,6,48,0),emptySet())
        assertEquals(100f,g.unit,0f)
        assertEquals(200f,g.left,0f);assertEquals(0f,g.top,0f)
        assertEquals(600f,g.right,0f);assertEquals(600f,g.bottom,0f)
    }
    @Test fun squareCellsFitAndCenterInTallerView(){
        val g=WidgetGridPreviewGeometry(400,800,GridMetrics(4,6,48,0),emptySet())
        assertEquals(100f,g.unit,0f)
        assertEquals(0f,g.left,0f);assertEquals(100f,g.top,0f)
        assertEquals(600f,g.y(20),0f);assertEquals(300f,g.x(23),0f)
    }
    @Test fun lineCountScalesWithAxesNotCellCount(){
        val g=WidgetGridPreviewGeometry(600,800,GridMetrics(6,8,48,0),emptySet())
        assertEquals((6+8+2)*4,g.lines.size)
        assertArrayEquals(floatArrayOf(0f,0f,0f,800f),g.lines.copyOfRange(0,4),0f)
        assertArrayEquals(floatArrayOf(0f,800f,600f,800f),g.lines.takeLast(4).toFloatArray(),0f)
    }
    @Test fun occupiedRectsAreClippedToValidSlotsAndSorted(){
        val g=WidgetGridPreviewGeometry(400,600,GridMetrics(4,6,48,0),setOf(23,0,-1,24))
        assertArrayEquals(floatArrayOf(2f,2f,98f,98f,302f,502f,398f,598f),g.occupiedRects,0f)
    }
    @Test fun tinyCellInsetsDoNotProduceInvertedRects(){
        val g=WidgetGridPreviewGeometry(12,24,GridMetrics(4,6,48,0),setOf(0))
        assertTrue(g.occupiedRects.isEmpty())
        assertEquals(3f,g.unit,0f)
    }
    @Test fun preLayoutProjectionRetainsFiniteMinimumUnit(){
        val g=WidgetGridPreviewGeometry(0,0,GridMetrics(4,6,48,0),setOf(0))
        assertEquals(1f,g.unit,0f)
        assertTrue(g.lines.all{it.isFinite()})
    }
    @Test fun fortyRowPreviewUsesBoundedAxisGeometry(){
        val g=WidgetGridPreviewGeometry(320,400,GridMetrics(8,40,48,0),setOf(319))
        assertEquals(200,g.lines.size)
        assertEquals(4,g.occupiedRects.size)
        assertEquals(g.bottom-2f,g.occupiedRects[3],0f)
    }
    @Test(expected=IllegalArgumentException::class)
    fun invalidAxisIsRejected(){WidgetGridPreviewGeometry(100,100,GridMetrics(0,5,48,0),emptySet())}
}
