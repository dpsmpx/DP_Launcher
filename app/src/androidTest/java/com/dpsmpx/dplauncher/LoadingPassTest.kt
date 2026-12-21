// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.os.SystemClock
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LoadingPassTest {
    private fun exercise(measure: Boolean = true, block: (FrameLayout, LinearLayout, LoadingPass) -> Unit) {
        val inst = InstrumentationRegistry.getInstrumentation()
        var outcome: Result<Unit>? = null
        inst.runOnMainSync {
            outcome = runCatching {
                val host = FrameLayout(inst.targetContext)
                val root = LinearLayout(host.context).apply { orientation = LinearLayout.VERTICAL }
                val label = TextView(host.context)
                host.addView(root)
                root.addView(label)
                val pass = LoadingPass()
                if (measure) pass.start(SystemClock.elapsedRealtime())
                pass.watch(host, root, label)
                block(host, root, pass)
            }
        }
        requireNotNull(outcome).getOrThrow()
    }

    @Test fun unmeasuredLoadingStillReusesExactlyOneContainer() = exercise(measure = false) { host, root, pass ->
        assertNull(pass.frame)
        assertFalse(host.viewTreeObserver.dispatchOnPreDraw())
        assertTrue(pass.consume(host, root, true))
        assertSame(root, host.getChildAt(0))
        assertEquals(0, root.childCount)
        assertNull(pass.frame)
        assertFalse(pass.consume(host, root, true))
    }

    @Test fun loadingDrawContinuesAndOnlyItsLabelIsConsumed() = exercise { host, root, pass ->
        assertFalse(host.viewTreeObserver.dispatchOnPreDraw())
        assertFalse(host.viewTreeObserver.dispatchOnPreDraw())
        assertTrue(pass.consume(host, root, true))
        assertSame(root, host.getChildAt(0))
        assertEquals(0, root.childCount)
        assertFalse(pass.consume(host, root, true))
    }

    @Test fun otherChildrenAndReplacedLabelsArePreserved() = exercise { host, root, pass ->
        val extra = View(root.context)
        root.addView(extra)
        assertFalse(pass.consume(host, root, true))
        assertEquals(2, root.childCount)
        pass.watch(host, root, root.getChildAt(0))
        root.removeViewAt(0)
        assertFalse(pass.consume(host, root, true))
        assertSame(extra, root.getChildAt(0))
    }

    @Test fun ineligibleScreenLosesReuseAndNeverCancelsDraw() = exercise { host, root, pass ->
        assertFalse(pass.consume(host, root, false))
        assertFalse(pass.consume(host, root, true))
        assertFalse(host.viewTreeObserver.dispatchOnPreDraw())
        assertEquals(1, root.childCount)
    }

    @Test fun replacedContainerIsLeftUntouched() = exercise { host, root, pass ->
        host.removeView(root)
        assertFalse(pass.consume(host, root, true))
        assertEquals(1, root.childCount)
        assertFalse(host.viewTreeObserver.dispatchOnPreDraw())
    }
}
