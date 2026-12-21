// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import com.dpsmpx.dplauncher.core.CatalogScanEpoch
import org.junit.Assert.*
import org.junit.Test

class LoadingFrameTest {
    private fun frame() = LoadingFrame(0, 100, 8_000)

    @Test fun queuedResultCanSkipExactlyOnePass() {
        val f = frame()
        f.callbackPosted(124)
        assertFalse(f.beforeDraw(125, 12_000, true))
        assertTrue(f.beforeDraw(126, 14_000, true))
        f.entered(123, 130, 15_000, 73, 82)
        assertEquals("loading_frame_v1 state=deferred worker_offset_ms=23 pre_offset_ms=25 "+
            "dispatch_ms=7 main_cpu_us=7 pre_to_entry_cpu_us=3 dispatch_process_cpu_ms=9", f.record())
    }

    @Test fun workerStillRunningDoesNotBlockOrCancelALaterPass() {
        val f = frame()
        assertTrue(f.beforeDraw(120, 10_000, true))
        f.callbackPosted(130)
        assertTrue(f.beforeDraw(135, 14_000, true))
        f.entered(129, 150, 17_000, 5, 5)
        assertTrue(f.record()!!.contains("state=allowed worker_offset_ms=29 pre_offset_ms=20"))
        assertTrue(f.record()!!.endsWith("pre_to_entry_cpu_us=7 dispatch_process_cpu_ms=0"))
    }

    @Test fun invalidatedScanAndIneligibleUiNeverCancelDrawing() {
        val epoch = CatalogScanEpoch()
        val f = LoadingFrame(epoch.capture(), 100, 0)
        f.callbackPosted(110)
        epoch.invalidate()
        assertTrue(f.beforeDraw(120, 5000, epoch.isCurrent(f.epoch)))
        val inactive = frame()
        inactive.callbackPosted(116)
        assertTrue(inactive.beforeDraw(117, 9000, false))
    }

    @Test fun noSignalCanLeakIntoARetry() {
        val obsolete = frame()
        val retry = frame()
        obsolete.callbackPosted(110)
        assertTrue(retry.beforeDraw(120, 9000, true))
        assertNull(obsolete.record())
    }

    @Test fun callbackBeforeLoadingTraversalHasNoInventedDraw() {
        val f = frame()
        f.entered(100, 100, 8_000, 1, 1)
        f.callbackPosted(100)
        assertTrue(f.beforeDraw(101, 9_000, true))
        assertEquals("loading_frame_v1 state=unseen worker_offset_ms=0 pre_offset_ms=-1 "+
            "dispatch_ms=0 main_cpu_us=0 pre_to_entry_cpu_us=-1 dispatch_process_cpu_ms=0", f.record())
    }

    @Test fun invalidCpuIsIndependentOfElapsedAndProcessClocks() {
        val f = frame()
        assertTrue(f.beforeDraw(130, 7_000, true))
        f.entered(120, 140, 11_000, 10, 9)
        assertTrue(f.record()!!.endsWith("main_cpu_us=3 pre_to_entry_cpu_us=-1 dispatch_process_cpu_ms=-1"))
        val unavailable = LoadingFrame(0, 1, -1)
        unavailable.entered(4, 5, -1, 0, 2)
        assertTrue(unavailable.record()!!.endsWith("main_cpu_us=-1 pre_to_entry_cpu_us=-1 dispatch_process_cpu_ms=2"))
    }

    @Test fun invalidTimeOrderIsNeverPublished() {
        for ((worker, entry) in listOf(99L to 150L, 140L to 130L, 115L to 119L)) {
            val f = frame()
            f.beforeDraw(120, 10000, true)
            f.entered(worker, entry, 12000, 1, 2)
            assertNull(f.record())
        }
        val race = frame()
        race.callbackPosted(131)
        assertTrue(race.beforeDraw(130, 11000, true))
    }
}
