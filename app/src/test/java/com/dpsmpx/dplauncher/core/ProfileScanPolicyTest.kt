// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class ProfileScanPolicyTest{
    private val personal="app:com.test"
    private val work=ProfileIdentity.scope("12345678-1234-1234-1234-123456789abc",12)+"com.test"
    @Test fun secondaryRevalidationRequiresSameScopeAndLiveReadiness(){
        val scope=work.substringBeforeLast(':')+":"
        for(before in ProfileScanState.entries)for(live in ProfileScanState.entries){
            val expected=if(!ProfileScanPolicy.isReady(before))before else if(live==ProfileScanState.READY)before else live
            assertEquals(expected,ProfileScanPolicy.revalidated(before,live,scope,scope))
        }
        for(before in listOf(ProfileScanState.READY,ProfileScanState.EMPTY)){
            assertEquals(ProfileScanState.UNAVAILABLE,ProfileScanPolicy.revalidated(before,ProfileScanState.READY,scope,null))
            assertEquals(ProfileScanState.UNAVAILABLE,ProfileScanPolicy.revalidated(before,ProfileScanState.READY,scope,scope+"changed:"))
            assertEquals(ProfileScanState.UNAVAILABLE,ProfileScanPolicy.revalidated(before,ProfileScanState.READY,null,null))
        }
    }
    @Test fun removingRejectedScopeKeepsPersonalAndOtherProfiles(){
        val scope=work.substringBeforeLast(':')+":"
        val other=ProfileIdentity.scope("12345678-1234-1234-1234-123456789abc",123)+"com.test"
        val scanned=linkedMapOf(personal to "personal",work to "work",scope+"other" to "other",other to "independent")
        assertSame(scanned,ProfileScanPolicy.withoutScopes(scanned,emptySet()))
        assertEquals(mapOf(personal to "personal",other to "independent"),ProfileScanPolicy.withoutScopes(scanned,setOf(scope)))
        assertEquals(scanned,ProfileScanPolicy.withoutScopes(scanned,setOf("app:")))
    }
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
    @Test fun catalogDeltaDetectsAddRemoveAndPrimaryComponentChange(){
        val before=linkedMapOf("app:a" to listOf("A"),"app:b" to listOf("B"),
            "app:c" to listOf("C"),work to listOf("W"))
        val next=linkedMapOf("app:a" to listOf("A","Alternate"),"app:b" to listOf("Other"),
            "app:d" to listOf("D"),work to listOf("W"))
        assertEquals(setOf("app:b","app:c","app:d"),
            ProfileScanPolicy.changedKeys(before,next){a,b->a.firstOrNull()==b.firstOrNull()})
        assertTrue(ProfileScanPolicy.changedKeys(before,before){a,b->a==b}.isEmpty())
    }
    @Test fun catalogDeltaKeepsProfilesWithSamePackageSeparate(){
        val before=mapOf(personal to "A",work to "A")
        assertEquals(setOf(work),ProfileScanPolicy.changedKeys(before,mapOf(personal to "A")){a,b->a==b})
        assertEquals(setOf(personal),ProfileScanPolicy.changedKeys(before,mapOf(personal to "B",work to "A")){a,b->a==b})
    }
    @Test fun catalogDeltaAndMergeScaleWithoutLosingStableIds(){
        for(size in listOf(50,200,500,2000)){
            val previous=(0 until size).associate{"app:fixture.$it" to "Component$it"}
            val next=previous.toMutableMap().apply{
                remove("app:fixture.0");put("app:fixture.1","Changed");put("app:new","New")
            }
            val merged=ProfileScanPolicy.merge(next,previous,ProfileScanState.READY,emptySet())
            assertEquals(next,merged)
            assertEquals(setOf("app:fixture.0","app:fixture.1","app:new"),
                ProfileScanPolicy.changedKeys(previous,merged){a,b->a==b})
            assertEquals(size,merged.size)
            val retained=ProfileScanPolicy.merge(emptyMap(),previous,ProfileScanState.UNAVAILABLE,setOf("app:fixture.0"))
            assertEquals(size-1,retained.size)
            assertEquals(setOf("app:fixture.0"),ProfileScanPolicy.changedKeys(previous,retained){a,b->a==b})
        }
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
