// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class GestureOwnershipTest{
    @Test fun singleStreamCanCompleteAndRelease(){
        val g=GestureOwnership<String>()
        assertFalse(g.busy);assertTrue(g.begin("left"));assertTrue(g.owns("left"))
        assertFalse(g.owns("right"));g.end("right");assertTrue(g.owns("left"))
        g.end("left");assertFalse(g.busy);assertTrue(g.begin("bottom"))
    }
    @Test fun overlappingEdgesCancelBothUntilAllReleased(){
        for(first in listOf("left","right","bottom"))for(second in listOf("left","right","bottom").filter{it!=first}){
            val g=GestureOwnership<String>()
            assertTrue(g.begin(first));assertFalse(g.begin(second))
            assertFalse(g.owns(first));assertFalse(g.owns(second))
            g.end(second);assertTrue(g.busy);assertFalse(g.owns(first))
            g.end(first);assertFalse(g.busy);assertTrue(g.begin(second))
        }
    }
    @Test fun multiPointerAndDuplicateDownCannotRearm(){
        val g=GestureOwnership<String>()
        assertTrue(g.begin("left"));g.invalidate("left");assertFalse(g.owns("left"))
        assertFalse(g.begin("right"));g.end("left");assertFalse(g.owns("right"))
        g.end("right");assertTrue(g.begin("left"))
        assertFalse(g.begin("left"));assertFalse(g.owns("left"))
        g.reset();assertFalse(g.busy);assertTrue(g.begin("left"))
    }
    @Test fun feedbackInterruptInvalidatesExistingStreamsWithoutBlockingNextGesture(){
        val g=GestureOwnership<String>()
        g.invalidateAll()
        assertTrue(g.begin("left"))
        g.invalidateAll()
        assertTrue(g.busy);assertFalse(g.owns("left"))
        assertFalse(g.begin("right"))
        g.end("left");assertFalse(g.owns("right"))
        g.end("right");assertFalse(g.busy)
        assertTrue(g.begin("bottom"));assertTrue(g.owns("bottom"))
    }
    @Test fun lateDetachCannotAffectNewWindow(){
        val g=GestureOwnership<Any>()
        val old=Any();val next=Any()
        assertTrue(g.begin(old));g.reset();assertTrue(g.begin(next))
        g.invalidate(old);g.end(old);assertTrue(g.owns(next))
    }
}
