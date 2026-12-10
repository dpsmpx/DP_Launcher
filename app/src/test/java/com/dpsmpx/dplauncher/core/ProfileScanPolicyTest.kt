// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class ProfileScanPolicyTest{
    private val personal="app:com.test"
    private val work=ProfileIdentity.scope("12345678-1234-1234-1234-123456789abc",12)+"com.test"
    @Test fun nonAuthoritativePersonalScanRetainsOnlyPersonalCache(){
        for(state in ProfileScanState.entries.filter{it!=ProfileScanState.READY}){
            assertEquals(mapOf(personal to "personal"),ProfileScanPolicy.merge(emptyMap(),mapOf(personal to "personal",work to "work"),state,emptySet()))
        }
        assertTrue(ProfileScanPolicy.merge(emptyMap<String,String>(),mapOf(personal to "personal"),ProfileScanState.READY,emptySet()).isEmpty())
    }
    @Test fun latestScanWinsAndUnavailableAppsNeverReturn(){
        val previous=mapOf(personal to "old",work to "old work")
        val scanned=mapOf(personal to "new",work to "new work")
        assertEquals(scanned,ProfileScanPolicy.merge(scanned,previous,ProfileScanState.UNAVAILABLE,emptySet()))
        assertEquals(mapOf(work to "new work"),ProfileScanPolicy.merge(scanned,previous,ProfileScanState.READY,setOf(personal)))
    }
    @Test fun launchPolicyRequiresVisibleReadyExactOptIn(){
        for(secondary in listOf(false,true))for(optedIn in listOf(false,true))
        for(visible in listOf(false,true))for(ready in listOf(false,true)){
            assertEquals(visible&&ready&&(!secondary||optedIn),ProfileScanPolicy.mayLaunch(secondary,optedIn,visible,ready))
        }
    }
    @Test fun countsSeparatePausedAndFailedProfiles(){
        val s=ProfileScanSummary(ProfileScanState.READY,true,true,ProfileScanState.entries)
        assertEquals(2,s.readyCount);assertEquals(2,s.pausedCount);assertEquals(1,s.unavailableCount)
        assertTrue(s.enumerationFailed)
    }
}
