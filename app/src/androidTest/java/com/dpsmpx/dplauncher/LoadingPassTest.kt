// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.os.SystemClock
import android.view.View
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LoadingPassTest {
    private fun exercise(block: (View, LoadingPass) -> Unit) {
        val inst = InstrumentationRegistry.getInstrumentation()
        var outcome: Result<Unit>? = null
        inst.runOnMainSync {
            outcome = runCatching { block(View(inst.targetContext), LoadingPass()) }
        }
        requireNotNull(outcome).getOrThrow()
    }

    @Test fun queuedPlaceholderCancelsOnlyOnceEvenAfterRetry() = exercise { host, pass ->
        val first = pass.start(1, SystemClock.elapsedRealtime())
        var checks = 0
        pass.watch(host, { true }) { ++checks; it == 1L }
        first.callbackPosted(SystemClock.elapsedRealtime())
        // dispatchOnPreDraw returns true if a listener cancelled this pass.
        assertTrue(host.viewTreeObserver.dispatchOnPreDraw())
        assertFalse(host.viewTreeObserver.dispatchOnPreDraw())
        assertEquals(1, checks)
        pass.start(2, SystemClock.elapsedRealtime()).callbackPosted(SystemClock.elapsedRealtime())
        pass.watch(host, { true }) { true }
        assertFalse(host.viewTreeObserver.dispatchOnPreDraw())
    }

    @Test fun replacedRootAndSupersededAttemptCannotSuppressDraw() = exercise { host, pass ->
        pass.start(1, SystemClock.elapsedRealtime()).callbackPosted(SystemClock.elapsedRealtime())
        pass.watch(host, { true }) { error("superseded attempt") }
        pass.start(2, SystemClock.elapsedRealtime()).callbackPosted(SystemClock.elapsedRealtime())
        pass.watch(host, { false }) { error("detached root") }
        assertFalse(host.viewTreeObserver.dispatchOnPreDraw())
        pass.watch(host, { true }) { false }
        assertFalse(host.viewTreeObserver.dispatchOnPreDraw())
    }

    @Test fun slowScanLeavesLoadingViewDrawable() = exercise { host, pass ->
        val pending = pass.start(1, SystemClock.elapsedRealtime())
        pass.watch(host, { true }) { true }
        assertFalse(host.viewTreeObserver.dispatchOnPreDraw())
        pending.callbackPosted(SystemClock.elapsedRealtime())
        assertFalse(host.viewTreeObserver.dispatchOnPreDraw())
    }
}
