// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test
class GridAndPerfTest{
    @Test fun sparseSlots(){assertEquals(2005,GridSlots.count(5,12,2000));assertEquals(60,GridSlots.count(5,12,0));assertEquals(60,GridSlots.count(5,12,1))}
    @Test fun desktopBottomRowDoesNotAddSpareRow(){
        for(columns in listOf(1,5,7,12))for(rows in listOf(1,3,12,20)){
            val capacity=columns*rows
            assertEquals(capacity,GridSlots.desktopCount(columns,rows,0))
            assertEquals(capacity,GridSlots.desktopCount(columns,rows,capacity-columns+1))
            assertEquals(capacity,GridSlots.desktopCount(columns,rows,capacity))
            assertEquals(capacity+2*columns,GridSlots.desktopCount(columns,rows,capacity+1))
            assertEquals(capacity+columns,GridSlots.count(columns,rows,capacity))
        }
    }
    @Test fun visiblePositions(){assertEquals(3,GridSlots.visibleChildIndex(103,100,20));assertNull(GridSlots.visibleChildIndex(99,100,20));assertNull(GridSlots.visibleChildIndex(120,100,20))}
    @Test fun boundedSamples(){val p=PerfSamples(3);assertNull(p.summary());listOf(1L,5L,10L,20L).forEach(p::add);assertEquals(PerfSamples.Summary(3,10,20,20),p.summary());p.clear();assertNull(p.summary())}
    @Test fun animatedCadenceExcludesPausedIntervalsAndBoundsHistory(){
        val p=FrameTiming()
        p.record(100,5,true);assertNull(p.fps())
        p.record(150,7,true);assertEquals(20.0,p.fps()!!,0.001)
        p.pause();p.record(9000,3,true);assertEquals(20.0,p.fps()!!,0.001)
        p.record(9100,4,true);assertEquals(2000.0/150,p.fps()!!,0.001)
        p.record(9150,99,false);assertEquals(4,p.work.summary()!!.count)
        p.record(10000,2,true)
        repeat(120){p.record(10025L+it*25,2,true)}
        assertEquals(40.0,p.fps()!!,0.001);assertEquals(120,p.work.summary()!!.count)
        p.clear();assertNull(p.fps());assertNull(p.work.summary())
        p.record(20000,2,true);assertNull(p.fps())
    }
    @Test fun percentiles(){val p=PerfSamples(100);(1L..100L).forEach(p::add);assertEquals(PerfSamples.Summary(100,50,95,100),p.summary())}
}

class PreferenceSnapshotPerfTest{
    @Test fun rawSnapshotReusesOnlyExactCurrentPreference(){
        val cache=RawPreferenceSnapshot<List<String>>()
        var decodes=0
        fun read(raw:String)=cache.get(raw){decodes++;listOf(it)}
        val first=read("old")
        assertSame(first,read("old"))
        assertEquals(1,decodes)
        assertEquals(listOf("new"),read("new"))
        assertNotSame(first,read("old"))
        assertEquals(3,decodes)
        cache.clear()
        assertEquals(listOf("old"),read("old"))
        assertEquals(4,decodes)
    }
    @Test fun mergedUsageCachePreservesMaximumAndSnapshotIdentity(){
        val a=mapOf("a" to LaunchStat(10,20),"local" to LaunchStat(1,2))
        val b=mapOf("a" to LaunchStat(3,50),"system" to LaunchStat(5,6))
        val cache=UsageSnapshotCache()
        val first=cache.get(a,b)
        assertEquals(mapOf("a" to LaunchStat(10,50),"local" to LaunchStat(1,2),"system" to LaunchStat(5,6)),first)
        assertSame(first,cache.get(a,b))
        assertSame(a,cache.get(a,emptyMap()))
        assertSame(b,cache.get(emptyMap(),b))
        assertEquals(LaunchStat(15,50),cache.get(a+("a" to LaunchStat(15,20)),b)["a"])
        cache.clear()
        assertNotSame(first,cache.get(a,b))
    }
}
