// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class UsageEventAccumulatorTest{
    @Test fun consecutiveActivitiesCountOnceAndOtherPackagesSeparateSessions(){
        val scan=UsageEventAccumulator(setOf("app:a","app:b","profile:x:a"),10,100)
        assertTrue(scan.accept("a",10,true))
        assertTrue(scan.accept("a",11,true))
        assertTrue(scan.accept(null,0,false))
        assertTrue(scan.accept("external",12,true))
        assertTrue(scan.accept("a",15,true))
        assertTrue(scan.accept("b",100,true))
        assertEquals(mapOf("app:a" to LaunchStat(2,15),"app:b" to LaunchStat(1,100)),scan.complete())
    }
    @Test fun rowLimitIncludesNonForegroundAndDiscardsEntireOverflow(){
        val scan=UsageEventAccumulator(setOf("app:a"),0,100,2)
        assertTrue(scan.accept("a",1,true))
        assertTrue(scan.accept(null,2,false))
        assertEquals(mapOf("app:a" to LaunchStat(1,1)),scan.complete())
        assertFalse(scan.accept("a",3,true))
        assertNull(scan.complete());assertFalse(scan.accept("a",4,true))
    }
    @Test fun invalidForegroundRowsRejectPartialResult(){
        for((pkg,time) in listOf(null to 50L,"" to 50L,"a" to 9L,"a" to 101L,"a" to 19L)){
            val scan=UsageEventAccumulator(setOf("app:a"),10,100)
            assertTrue(scan.accept("a",20,true))
            assertFalse(scan.accept(pkg,time,true))
            assertNull(scan.complete())
        }
    }
    @Test fun nonpositiveForegroundTimeNeverProducesValidStats(){
        for(time in listOf(-1L,0L)){
            val scan=UsageEventAccumulator(setOf("app:a"),-10,100)
            assertFalse(scan.accept("a",time,true))
            assertNull(scan.complete())
        }
    }
    @Test fun noPersonalMatchProducesEmptyProjection(){
        val scan=UsageEventAccumulator(setOf("profile:x:a"),0,100)
        assertTrue(scan.accept("a",50,true))
        assertEquals(emptyMap<String,LaunchStat>(),scan.complete())
    }
}
