// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class NavigationProfileTest{
    @Test fun defaultsAndInvalidStoredValuesKeepDpGestures(){
        assertEquals(BottomMode.DP,BottomMode.fromStored(null))
        assertEquals(BottomMode.DP,BottomMode.fromStored("unknown"))
        assertEquals(SideMode.BACK,SideMode.fromStored(null))
        assertEquals(setOf(NavEdge.LEFT,NavEdge.RIGHT,NavEdge.BOTTOM),NavigationProfile(SideMode.BACK,SideMode.BACK,BottomMode.DP).edges())
    }
    @Test fun independentSidesAndDisabledRegions(){
        val p=NavigationProfile(SideMode.OFF,SideMode.HOME,BottomMode.OFF)
        assertEquals(setOf(NavEdge.RIGHT),p.edges())
        assertNull(p.side(NavEdge.LEFT))
        assertEquals(NavAction.HOME,p.side(NavEdge.RIGHT))
        assertEquals(BottomZones(false,false,false),p.bottomZones(true,true,true))
        assertTrue(NavigationProfile(SideMode.OFF,SideMode.OFF,BottomMode.OFF).edges().isEmpty())
    }
    @Test fun singleSwipeModesNeverRequireHoldOrCarousel(){
        for(mode in listOf(BottomMode.HOME,BottomMode.RECENTS)){
            val p=NavigationProfile(SideMode.BACK,SideMode.BACK,mode)
            val g=BottomGesture()
            g.down(100f,600f,0,p.bottomZones(true,true,true))
            val expected=if(mode==BottomMode.HOME)BottomPhase.HOME else BottomPhase.RECENTS
            assertEquals(expected,p.feedback(g.move(100f,530f,100)).phase)
            assertEquals(expected,p.feedback(g.tick(600)).phase)
            assertEquals(expected,p.feedback(g.up(100f,530f,650)).phase)
            assertEquals(BottomZones(true,false,false),p.bottomZones(true,true,true))
        }
        val dp=NavigationProfile(SideMode.BACK,SideMode.BACK,BottomMode.DP)
        assertEquals(BottomZones(true,true,true),dp.bottomZones(true,true,true))
        assertEquals(BottomZones(false,false,false),dp.bottomZones(false,false,false))
    }
    @Test fun controlsFollowSelectedModesWithoutChangingStoredValues(){
        for(left in SideMode.entries)for(right in SideMode.entries)for(bottom in BottomMode.entries){
            val p=NavigationProfile(left,right,bottom)
            for(carousel in listOf(false,true)){
                val s=p.sections(carousel)
                assertEquals(left!=SideMode.OFF,s.left)
                assertEquals(right!=SideMode.OFF,s.right)
                assertEquals(bottom!=BottomMode.OFF,s.bottom)
                val hold=bottom==BottomMode.DP||bottom==BottomMode.SWITCHER
                assertEquals(hold||bottom==BottomMode.HOME,s.home)
                assertEquals(hold||bottom==BottomMode.RECENTS,s.recents)
                assertEquals(hold,s.advanced)
                assertEquals(bottom==BottomMode.DP&&carousel,s.carousel)
                assertEquals(p.edges().size,listOf(s.left,s.right,s.bottom).count{it})
            }
        }
    }
}
