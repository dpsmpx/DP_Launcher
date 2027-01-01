// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class SwitcherSelectionTest {
    private data class Target(val name: String)
    private val row = Target("A")
    private val selection = SwitcherSelection<Target>(10f).apply { reset(80f,100f) }

    @Test fun switcherUsesHoldAndNeverStartsLegacyCarousel() {
        val profile = NavigationProfile(SideMode.BACK,SideMode.BACK,BottomMode.fromStored("SWITCHER"))
        assertEquals(BottomMode.SWITCHER,profile.bottom)
        val zones = profile.bottomZones(true,true,true)
        assertFalse(zones.carousel)
        val gesture = BottomGesture()
        gesture.down(80f,600f,0,zones)
        gesture.move(140f,530f,100)
        assertEquals(BottomPhase.HOME,gesture.up(140f,530f,150).phase)
        gesture.down(80f,600f,200,zones)
        gesture.move(140f,530f,250)
        assertEquals(BottomPhase.HOME,gesture.tick(549).phase)
        assertEquals(BottomPhase.RECENTS,gesture.tick(550).phase)
        gesture.cancel()
        assertEquals(BottomPhase.CANCEL,gesture.up(140f,530f,560).phase)
    }

    @Test fun newlyLoadedAndUndrawnRowsAreInert() {
        selection.move(83f,102f,row)
        selection.presented()
        assertNull(selection.release(row))
        selection.move(80f,75f,row)
        assertNull(selection.release(row))
        selection.presented()
        assertSame(row,selection.release(row))
        assertNull(selection.release(row.copy()))
        assertNull(selection.release(null))
    }

    @Test fun scrollAndRefreshRequireFreshMovement() {
        selection.move(40f,100f,row)
        selection.presented()
        selection.reset(40f,100f)
        selection.move(40f,100f,row)
        selection.presented()
        assertNull(selection.release(row))
        selection.move(25f,100f,row)
        selection.presented()
        assertSame(row,selection.release(row))
    }

    @Test fun movingOutOrChangingTargetRevokesPresentation() {
        selection.move(80f,50f,row)
        selection.presented()
        selection.move(120f,50f,null)
        selection.move(80f,50f,row)
        assertNull(selection.release(row))
        selection.presented()
        selection.move(Float.NaN,50f,row)
        assertNull(selection.release(row))
    }
}
