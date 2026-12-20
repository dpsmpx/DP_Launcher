// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import org.junit.Assert.*
import org.junit.Test

class DesktopRenderTimingTest {
    private class Clock : RenderClock {
        var wallNs = 900L
        var cpuNs = 100L
        override fun elapsed() = wallNs
        override fun cpu() = cpuNs
    }

    private fun trace(kind: String = "grid", middleCpu: Long = 2_500L,
                      skip: Boolean = false, finishCpu: Long = 5_200L): DesktopRenderTiming {
        val clock = Clock()
        return DesktopRenderTiming(clock).apply {
            start()
            clock.wallNs = 2_000L
            rootReady()
            clock.wallNs = 2_899L
            layoutReady()
            clock.cpuNs = 1_000L
            slotsReady(kind)
            if (kind == "grid") {
                clock.wallNs = 4_900L
                clock.cpuNs = 2_100L
                gridCreated()
                clock.wallNs = 5_000L
                clock.cpuNs = middleCpu
                if (!skip) gridConfigured()
                clock.wallNs = 7_700L
                clock.cpuNs = 3_900L
                gridBound()
            }
            clock.wallNs = 9_899L
            clock.cpuNs = 4_800L
            gridReady()
            clock.wallNs = 10_900L
            clock.cpuNs = finishCpu
            finish()
        }
    }

    @Test fun roundedBoundariesAreSharedWithTheOriginalRecord() {
        val trace = trace()
        assertEquals("desktop_render_v1 grid=grid root_us=1 layout_us=0 slots_us=0 "+
            "grid_us=7 finish_us=2 total_us=10 cpu_us=5", trace.record())
        assertEquals("desktop_grid_v1 construct_us=3 configure_us=0 adapter_us=2 attach_us=2 "+
            "construct_cpu_us=2 configure_cpu_us=0 adapter_cpu_us=1 attach_cpu_us=1 grid_cpu_us=4",
            trace.gridRecord())
    }

    @Test fun unavailableOrReversedCpuDoesNotDiscardWallIntervals() {
        for (cpu in listOf(-1L, 2_099L, 4_000L)) {
            val trace = trace(middleCpu = cpu)
            val row = requireNotNull(trace.gridRecord())
            assertTrue(row.contains("construct_us=3 configure_us=0 adapter_us=2 attach_us=2"))
            assertEquals(5, Regex("_cpu_us=-1").findAll(row).count())
            assertTrue(trace.record().endsWith("cpu_us=5"))
        }
    }

    @Test fun invalidEndCounterCannotCertifyGridCpu() {
        for (cpu in listOf(-1L, 4_799L)) {
            val trace = trace(finishCpu = cpu)
            assertTrue(requireNotNull(trace.gridRecord()).endsWith("grid_cpu_us=-1"))
        }
        assertTrue(trace(finishCpu = -1L).record().endsWith("cpu_us=-1"))
    }

    @Test fun noGridBreakdownForOtherRenderersOrMissingBoundary() {
        for (kind in listOf("fixed", "spans")) {
            val trace = trace(kind)
            assertNull(trace.gridRecord())
            assertTrue(trace.record().startsWith("desktop_render_v1 grid=$kind "))
        }
        assertNull(trace(skip = true).gridRecord())
    }
}
