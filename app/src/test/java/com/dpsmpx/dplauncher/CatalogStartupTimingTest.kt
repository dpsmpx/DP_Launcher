// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import org.junit.Assert.*
import org.junit.Test

class CatalogStartupTimingTest {
    private fun timing(labels: Long? = 3456L, start: Long = 50_000L, end: Long = 54_990L) =
        CatalogStartupTiming(10, 12, 42, 62, 65, labels, start, end)

    @Test fun workerAndUiClocksAreSeparateAndDurationsRoundDown() {
        val sample = timing()
        sample.rendered(80)
        assertEquals("catalog_start_v1 schedule_ms=2 dispatch_ms=20 prepare_ms=3 "+
            "labels_cpu_us=3 reconcile_cpu_us=4 predraw_tail_ms=7", sample.record(87))
    }

    @Test fun missingOrReplacedRootCannotSupplyAFrameTail() {
        val sample = timing()
        assertTrue(sample.record(100)!!.endsWith("predraw_tail_ms=-1"))
        sample.rendered(90)
        assertTrue(sample.record(89)!!.endsWith("predraw_tail_ms=-1"))
        assertTrue(sample.record(90)!!.endsWith("predraw_tail_ms=0"))
        sample.rootReplaced()
        assertTrue(sample.record(100)!!.endsWith("predraw_tail_ms=-1"))
    }

    @Test fun missingAndReversedCpuDoNotMaskOtherEvidence() {
        assertTrue(timing(null).record(100)!!.contains("labels_cpu_us=-1 reconcile_cpu_us=4"))
        for (start in listOf(-1L, 54_991L)) {
            assertTrue(timing(0L,start).record(100)!!.contains("labels_cpu_us=0 reconcile_cpu_us=-1"))
        }
    }

    @Test fun nonMonotonicHandoffCannotBeReported() {
        assertNull(CatalogStartupTiming(10,20,30,29,40,null,0,0).record(90))
        assertNull(CatalogStartupTiming(10,20,30,39,35,null,0,0).record(90))
    }
}
