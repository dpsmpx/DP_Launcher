// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test
class GridAndPerfTest{
    @Test fun sparseSlots(){assertEquals(2005,GridSlots.count(5,12,2000));assertEquals(60,GridSlots.count(5,12,0));assertEquals(60,GridSlots.count(5,12,1))}
    @Test fun visiblePositions(){assertEquals(3,GridSlots.visibleChildIndex(103,100,20));assertNull(GridSlots.visibleChildIndex(99,100,20));assertNull(GridSlots.visibleChildIndex(120,100,20))}
    @Test fun boundedSamples(){val p=PerfSamples(3);assertNull(p.summary());listOf(1L,5L,10L,20L).forEach(p::add);assertEquals(PerfSamples.Summary(3,10,20,20),p.summary());p.clear();assertNull(p.summary())}
    @Test fun percentiles(){val p=PerfSamples(100);(1L..100L).forEach(p::add);assertEquals(PerfSamples.Summary(100,50,95,100),p.summary())}
}
