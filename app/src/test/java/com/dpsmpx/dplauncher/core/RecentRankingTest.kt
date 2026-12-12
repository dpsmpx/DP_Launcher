// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class RecentRankingTest{
    @Test fun componentOverridesRespectManifestAndFailClosed(){
        assertTrue(RecentRanking.effectiveEnabled(true,0))
        assertFalse(RecentRanking.effectiveEnabled(false,0))
        for(manifest in listOf(false,true)){
            assertTrue(RecentRanking.effectiveEnabled(manifest,1))
            for(setting in listOf(2,3,4,-1,5,Int.MAX_VALUE))
                assertFalse(RecentRanking.effectiveEnabled(manifest,setting))
        }
    }
    @Test fun launchPolicyRequiresEveryEligibilityCondition(){
        for(mask in 0 until 32){
            val app=mask and 1 != 0
            val activity=mask and 2 != 0
            val exported=mask and 4 != 0
            val suspended=mask and 8 != 0
            val permitted=mask and 16 != 0
            assertEquals(mask==23,RecentRanking.launchAllowed(app,activity,exported,suspended,permitted))
        }
    }
    @Test fun equalLatestTimestampsAreIndependentOfEnumeration(){
        for(order in listOf(listOf("b","a"),listOf("a","b"))){
            val r=RecentRanking("self",0,100)
            order.forEach{r.accept(it,90)}
            r.accept("older",40)
            assertEquals(listOf("b","older"),r.ranked())
        }
    }
    @Test fun staleOrImplicitLaunchTargetsAreRejected(){
        assertTrue(RecentRanking.sameLaunchTarget("pkg","pkg/.Main","pkg/.Main"))
        assertFalse(RecentRanking.sameLaunchTarget("pkg","pkg/.Main","pkg/.Other"))
        assertFalse(RecentRanking.sameLaunchTarget("pkg","other/.Main","other/.Main"))
        assertFalse(RecentRanking.sameLaunchTarget("pkg",null,null))
        assertFalse(RecentRanking.sameLaunchTarget("pkg","pkg/","pkg/"))
        assertFalse(RecentRanking.sameLaunchTarget("pkg","pkg","pkg"))
        assertFalse(RecentRanking.sameLaunchTarget("pkg","pkg/.Main",null))
    }
    @Test fun latestTimestampWinsEvenForUnorderedEvents(){
        val r=RecentRanking("self",100,900)
        r.accept("foreground",800);r.accept("older",200);r.accept("recent",700)
        r.accept("recent",300);r.accept("self",600);r.accept("old",99);r.accept("future",901)
        r.accept(null,899);r.accept("",899)
        assertEquals(listOf("recent","older"),r.ranked())
    }
    @Test fun tiesAreDeterministicAndLastForegroundExcluded(){
        val r=RecentRanking("self",0,100)
        r.accept("b",50);r.accept("a",50);r.accept("self",70)
        assertEquals(listOf("a","b"),r.ranked())
        r.accept("a",80)
        assertEquals(listOf("b"),r.ranked())
    }
}
