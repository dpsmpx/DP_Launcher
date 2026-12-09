// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test
class GridAndPerfTest{
    @Test fun sparseSlots(){assertEquals(2005,GridSlots.count(5,12,2000));assertEquals(60,GridSlots.count(5,12,0));assertEquals(60,GridSlots.count(5,12,1))}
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
