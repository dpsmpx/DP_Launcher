// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class RecommendationSelectionTest{
    @Test fun selectionTracksToggleAndRejectsInvalidIndex(){
        val selection=RecommendationSelection(2)
        assertFalse(selection.any)
        selection.set(-1,true);selection.set(2,true)
        assertFalse(selection.any)
        selection.set(1,true)
        assertTrue(selection.any)
        selection.set(1,false)
        assertFalse(selection.any)
    }
    @Test fun snapshotIsIndependent(){
        val selection=RecommendationSelection(2)
        selection.set(0,true)
        val before=selection.snapshot()
        before[0]=false
        assertTrue(selection.snapshot()[0])
        selection.set(1,true)
        assertFalse(before[1])
        assertTrue(selection.snapshot()[1])
    }
    @Test fun selectionStillRequiresLiveEligibility(){
        val a=Entry("app:a",Kind.APP,"A",Workspace.ROOT,0,0)
        val b=Entry("app:b",Kind.APP,"B",Workspace.ROOT,1,1)
        val selection=RecommendationSelection(2)
        selection.set(0,true);selection.set(1,true)
        assertEquals(listOf(a.id,b.id),UnusedPolicy.confirmed(listOf(a,b),selection.snapshot(),listOf(b,a)))
        assertNull(UnusedPolicy.confirmed(listOf(a,b),selection.snapshot(),listOf(a)))
        assertNull(UnusedPolicy.confirmed(listOf(a,b),selection.snapshot(),listOf(a,b.copy(label="Changed"))))
    }
}
