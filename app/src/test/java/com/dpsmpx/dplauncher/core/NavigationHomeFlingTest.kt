// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class NavigationHomeFlingTest {
    private val both = BottomZones(true,true,false)
    private fun swipe(distance: Float, duration: Long, dx: Float = 0f, threshold: Float = 44f,
                      enabled: Boolean = true, zones: BottomZones = both): BottomPhase {
        val g = BottomGesture(homeDistance=threshold)
        g.down(100f,600f,0,zones,enabled)
        g.move(100f+dx/2,600f-distance/2,duration/2)
        return g.up(100f+dx,600f-distance,duration).phase
    }

    @Test fun onlyDeliberateFastVerticalMotionCanShortenTheHomeThreshold() {
        assertEquals(BottomPhase.HOME,swipe(30f,50))
        assertEquals(BottomPhase.CANCEL,swipe(30f,51))
        assertEquals(BottomPhase.CANCEL,swipe(30f,45,enabled=false))
        assertEquals(BottomPhase.CANCEL,swipe(30f,45,zones=BottomZones(false,true,false)))
        assertEquals(BottomPhase.CANCEL,swipe(30f,45,dx=18f))
        assertEquals(BottomPhase.CANCEL,swipe(23f,28,threshold=32f))
        assertEquals(BottomPhase.CANCEL,swipe(59f,70,threshold=100f))
        assertEquals(BottomPhase.HOME,swipe(60f,100,threshold=100f))
        assertEquals(BottomPhase.CANCEL,swipe(60f,101,threshold=100f))
        assertEquals(BottomPhase.HOME,swipe(45f,185,dx=70f))
    }

    @Test fun timestampsComeFromMotionEvenWithBatchedEventsAndLateHoldTicks() {
        val g = BottomGesture()
        g.down(0f,500f,100,both,true,25)
        g.tick(170)
        g.move(0f,480f,190,42)
        assertEquals(BottomPhase.HOME,g.up(0f,470f,190,65).phase)
        g.down(0f,500f,200,both,true,100)
        g.move(0f,480f,225,129)
        assertEquals(BottomPhase.CANCEL,g.up(0f,470f,240,125).phase)
        assertEquals(BottomPhase.CANCEL,swipe(35f,0))
    }

    @Test fun reversalPauseCancelOrLostOwnerCannotReactivateHome() {
        val g = BottomGesture()
        for (height in listOf(560f,545f)) {
            g.down(100f,600f,0,both,true)
            g.move(100f,height,25)
            assertEquals(BottomPhase.CANCEL,g.up(100f,570f,40).phase)
        }
        g.down(100f,600f,0,both,true)
        g.move(100f,565f,12)
        assertEquals(BottomPhase.CANCEL,g.up(100f,565f,56).phase)
        g.down(100f,600f,0,both,true)
        g.cancel()
        assertEquals(BottomPhase.CANCEL,g.up(100f,565f,35).phase)
        assertEquals(BottomPhase.CANCEL,swipe(Float.NaN,35))
    }

    @Test fun holdAndCarouselRetainTheirOwnRules() {
        val g = BottomGesture(carouselDistance=24f)
        g.down(100f,600f,0,both,true)
        g.move(100f,550f,45)
        assertEquals(BottomPhase.RECENTS,g.up(100f,550f,400).phase)
        g.down(100f,600f,0,BottomZones(true,true,true),true)
        g.move(100f,570f,30)
        assertEquals(BottomPhase.CAROUSEL,g.move(104f,570f,35).phase)
        assertEquals(BottomPhase.CANCEL,g.up(104f,570f,40).phase)
    }
}
