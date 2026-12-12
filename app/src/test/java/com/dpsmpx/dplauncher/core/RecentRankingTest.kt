// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class RecentRankingTest{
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
