// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test
class WorkspaceGeometryTest{
    @Test fun emptyWorkspaceFillsViewport(){
        val g=WorkspaceGeometry.measure(336,701,48)
        assertEquals(7,g.columns);assertEquals(14,g.rows)
        assertEquals(98,g.count(2,false))
        assertEquals(77,g.heightAt(97))
        assertEquals(98,g.count(98,false))
        assertEquals(112,g.count(99,false))
        assertEquals(701,(0 until g.rows).sumOf{g.heightAt(it*g.columns)})
    }
    @Test fun dockAndNoDockFitAllVisibleRows(){
        for(height in listOf(701,645,720,664)){
            val g=WorkspaceGeometry.measure(336,height,48)
            assertEquals(g.capacity,g.count(g.capacity,false))
            assertEquals(height,(0 until g.rows).sumOf{g.heightAt(it*g.columns)})
            assertTrue(g.count(g.capacity+1,false)>g.capacity)
        }
    }
    @Test fun measuredViewportSupersedesFallbackWithoutChangingSlots(){
        val viewport=WorkspaceViewport()
        val estimate=336 to 701
        assertEquals(estimate,viewport.resolve(estimate))
        viewport.observe(estimate,336 to 672)
        assertEquals(336 to 672,viewport.resolve(estimate))
        val g=WorkspaceGeometry.measure(viewport.resolve(estimate).first,viewport.resolve(estimate).second,48)
        assertEquals(98,g.count(98,false))
        assertEquals(112,g.count(99,false))
    }
    @Test fun newWindowDoesNotReuseOldMeasurement(){
        val viewport=WorkspaceViewport()
        viewport.observe(336 to 701,336 to 672)
        assertEquals(701 to 336,viewport.resolve(701 to 336))
        viewport.observe(701 to 336,680 to 336)
        assertEquals(336 to 701,viewport.resolve(336 to 701))
        assertEquals(680 to 336,viewport.resolve(701 to 336))
    }
    @Test fun temporaryInvalidLayoutDoesNotReplacePositiveMeasurement(){
        val viewport=WorkspaceViewport()
        val estimate=336 to 701
        viewport.observe(estimate,336 to 672)
        viewport.observe(estimate,0 to 0)
        viewport.observe(estimate,336 to -1)
        assertEquals(336 to 672,viewport.resolve(estimate))
    }
    @Test fun fixedCapacity(){val g=WorkspaceGeometry.measure(320,480,48);assertEquals(60,g.count(100,true))}
    @Test fun systemEdges(){assertEquals(36,WorkspaceGeometry.edge(6,24,12,true));assertEquals(12,WorkspaceGeometry.edge(6,24,12,false));assertEquals(6,WorkspaceGeometry.edge(6,0,0,false))}
    @Test fun emptySwipeAnywhere(){assertTrue(WorkspaceGeometry.searchSwipe(true,false,true,0f,40f,32f));assertTrue(WorkspaceGeometry.searchSwipe(true,true,false,0f,40f,32f));assertFalse(WorkspaceGeometry.searchSwipe(true,false,false,0f,40f,32f));assertFalse(WorkspaceGeometry.searchSwipe(true,false,true,40f,40f,32f));assertFalse(WorkspaceGeometry.searchSwipe(false,true,true,0f,40f,32f))}
}
