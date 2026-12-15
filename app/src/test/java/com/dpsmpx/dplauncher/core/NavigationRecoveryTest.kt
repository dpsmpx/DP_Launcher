// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class NavigationRecoveryTest{
    @Test fun boundedBackoffDoesNotSpinAfterExhaustion(){
        val recovery=NavigationOverlayRecovery()
        assertEquals(250L,recovery.nextDelay())
        assertEquals(750L,recovery.nextDelay())
        assertEquals(2000L,recovery.nextDelay())
        repeat(100){assertNull(recovery.nextDelay())}
    }
    @Test fun freshLifecycleOrSuccessfulAttachRenewsBudget(){
        val recovery=NavigationOverlayRecovery()
        repeat(4){recovery.nextDelay()}
        recovery.reset()
        assertEquals(250L,recovery.nextDelay())
        recovery.reset()
        assertEquals(250L,recovery.nextDelay())
    }
    @Test fun onlyFullDpProfileCanReplaceTheDesktopBar(){
        for(left in SideMode.values())for(right in SideMode.values())for(bottom in BottomMode.values()){
            val complete=bottom==BottomMode.DP&&(left==SideMode.BACK||right==SideMode.BACK)
            assertEquals(complete,HomeNavigationPolicy.complete(NavigationProfile(left,right,bottom)))
        }
    }
    @Test fun hideRequiresKnownGesturalModeAndEverySafetyCondition(){
        for(mode in listOf(null,-1,0,1,2,3))for(preferred in listOf(false,true))
        for(ready in listOf(false,true))for(resumed in listOf(false,true))
        for(focused in listOf(false,true))for(desktop in listOf(false,true))
        for(multiWindow in listOf(false,true)){
            assertEquals(preferred&&mode==2&&ready&&resumed&&focused&&desktop&&!multiWindow,
                HomeNavigationPolicy.hide(preferred,mode,ready,resumed,focused,desktop,multiWindow))
        }
    }
}
