// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import org.junit.Assert.*
import org.junit.Test

class LoadingFrameTest {
    private fun frame() = LoadingFrame(100, 8_000)

    @Test fun firstObservationSurvivesRelayoutAndReuse() {
        val f = frame()
        f.beforeDraw(125, 12_000)
        f.beforeDraw(126, 14_000)
        f.entered(123, 130, 15_000, 73, 82)
        f.rootReused()
        assertEquals("loading_frame_v1 state=allowed reused=1 worker_offset_ms=23 pre_offset_ms=25 "+
            "dispatch_ms=7 main_cpu_us=7 pre_to_entry_cpu_us=3 dispatch_process_cpu_ms=9", f.record())
    }

    @Test fun workerStillRunningAtFirstPass() {
        val f = frame()
        f.beforeDraw(120, 10_000)
        f.entered(129, 150, 17_000, 5, 5)
        assertTrue(f.record()!!.contains("state=allowed reused=0 worker_offset_ms=29 pre_offset_ms=20"))
        assertTrue(f.record()!!.endsWith("pre_to_entry_cpu_us=7 dispatch_process_cpu_ms=0"))
    }

    @Test fun unfinishedScanHasNoRecord() {
        val f = frame()
        f.beforeDraw(124, 9_000)
        assertNull(f.record())
    }

    @Test fun retryDoesNotBorrowPreviousLoadingPass() {
        val obsolete = frame()
        obsolete.beforeDraw(103, 10_000)
        obsolete.rootReused()
        val retry = frame()
        retry.entered(106, 112, 11_000, 0, 0)
        assertTrue(retry.record()!!.contains("state=unseen reused=0"))
        assertNull(obsolete.record())
    }

    @Test fun callbackBeforeLoadingTraversalHasNoInventedDraw() {
        val f = frame()
        f.entered(100, 100, 8_000, 1, 1)
        f.beforeDraw(101, 9_000)
        assertEquals("loading_frame_v1 state=unseen reused=0 worker_offset_ms=0 pre_offset_ms=-1 "+
            "dispatch_ms=0 main_cpu_us=0 pre_to_entry_cpu_us=-1 dispatch_process_cpu_ms=0", f.record())
    }

    @Test fun invalidCpuIsIndependentOfElapsedAndProcessClocks() {
        val f = frame()
        f.beforeDraw(130, 7_000)
        f.entered(120, 140, 11_000, 10, 9)
        assertTrue(f.record()!!.endsWith("main_cpu_us=3 pre_to_entry_cpu_us=-1 dispatch_process_cpu_ms=-1"))
        val unavailable = LoadingFrame(1, -1)
        unavailable.entered(4, 5, -1, 0, 2)
        assertTrue(unavailable.record()!!.endsWith("main_cpu_us=-1 pre_to_entry_cpu_us=-1 dispatch_process_cpu_ms=2"))
    }

    @Test fun invalidTimeOrderIsNeverPublished() {
        for ((worker, entry) in listOf(99L to 150L, 140L to 130L, 115L to 119L)) {
            val f = frame()
            f.beforeDraw(120, 10000)
            f.entered(worker, entry, 12000, 1, 2)
            assertNull(f.record())
        }
    }
}
