// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.os.Debug
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.GridView
import android.widget.ListAdapter
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.Entry
import java.util.concurrent.CountDownLatch
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit

/** Disposable instrumentation only. Observe the actual adapter, without
 * putting a clock read or callback in the shipping getView path. */
internal class WorkspaceGridProbe(private val window: Window, private val grid: GridView) {
    private val inst = InstrumentationRegistry.getInstrumentation()

    private fun <T> onMain(block: () -> T): T {
        val task = FutureTask<T> { block() }
        inst.runOnMainSync(task)
        return task.get()
    }

    private class Bindings(private val source: WorkspaceGridAdapter) : ListAdapter by source {
        var calls = 0
        var reused = 0
        var icons = 0
        var wallNs = 0L
        var cpuNs = 0L
        fun reset() {
            calls = 0
            reused = 0
            icons = 0
            wallNs = 0
            cpuNs = 0
        }

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val start = SystemClock.elapsedRealtimeNanos()
            val before = Debug.threadCpuTimeNanos()
            val view = source.getView(position, convertView, parent)
            val after = Debug.threadCpuTimeNanos()
            wallNs += SystemClock.elapsedRealtimeNanos() - start
            cpuNs = if (before < 0 || after < before || cpuNs < 0) -1 else cpuNs + (after - before)
            calls++
            if (view === convertView) reused++
            if (source.getItem(position) != null) icons++
            return view
        }
    }

    /** Run after the original reachability and virtualization assertions.
     * Rebinding starts with an empty recycler, separate from a cold app start. */
    fun measure(folder: Boolean) {
        val original = onMain {
            check(grid.isAttachedToWindow && grid.childCount > 0) { "Expected a laid-out workspace grid" }
            grid.adapter as WorkspaceGridAdapter
        }
        val probe = Bindings(original)
        try {
            phase(probe, if (folder) "folder_bind" else "desktop_bind", 0) {
                grid.adapter = probe
                grid.setSelection(0)
            }
            if (folder) {
                val distance = onMain { (grid.getChildAt(0).height / 2).coerceAtLeast(1) }
                phase(probe, "folder_forward", distance)
                phase(probe, "folder_back", -distance)
            }
        } finally {
            onMain { if (grid.adapter === probe) grid.adapter = original }
        }
    }

    private fun phase(probe: Bindings, scenario: String, delta: Int, setup: () -> Unit = {}) {
        val steps = if (delta == 0) 0 else 24
        WindowFrameProbe(window, scenario).use {
            val start = onMain {
                probe.reset()
                val first = grid.firstVisiblePosition
                setup()
                first
            }
            pace(probe, steps, delta)
            inst.waitForIdleSync()
            onMain {
                check(grid.isAttachedToWindow && grid.adapter === probe && !grid.isLayoutRequested) {
                    "$scenario grid changed or layout pending, attached=${grid.isAttachedToWindow}, "+
                        "sameAdapter=${grid.adapter === probe}, layout=${grid.isLayoutRequested}"
                }
                val first = grid.firstVisiblePosition
                val last = grid.lastVisiblePosition
                check(grid.childCount in 1 until grid.count && last - first + 1 == grid.childCount) {
                    "$scenario invalid visible range $first..$last, children=${grid.childCount}, count=${grid.count}"
                }
                check(probe.calls > 0) { "$scenario did not bind any cells" }
                val reached = when {
                    delta > 0 -> first > start && start == 0
                    delta < 0 -> first < start && first == 0
                    else -> first == 0
                }
                check(reached) { "$scenario first visible slot moved from $start to $first after $steps steps" }
                if (scenario != "desktop_bind") {
                    check(grid.childCount <= 128 && probe.icons == probe.calls) {
                        "$scenario attached=${grid.childCount}, icons=${probe.icons}, calls=${probe.calls}"
                    }
                    for (i in 0 until grid.childCount) {
                        val child = grid.getChildAt(i)
                        val entry = probe.getItem(first + i) as Entry
                        check(child.parent === grid && child.contentDescription == entry.label) {
                            "$scenario incorrect binding at slot ${first+i}"
                        }
                    }
                }
                Log.i("DPWindowFrames", "DP_GRID_BIND scenario=$scenario steps=$steps from=$start "+
                    "first=$first last=$last attached=${grid.childCount} count=${grid.count} "+
                    "calls=${probe.calls} reused=${probe.reused} icons=${probe.icons} "+
                    "wall_ns=${probe.wallNs} cpu_ns=${probe.cpuNs}")
            }
        }
    }

    // One scroll per animation callback and two more frames to observe layout
    // and let pending metrics arrive. Never issue scrolls in a tight UI loop.
    private fun pace(probe: Bindings, steps: Int, delta: Int) {
        val done = CountDownLatch(1)
        var remaining = steps + 2
        var error: Throwable? = null
        val next = object : Runnable {
            override fun run() {
                try {
                    check(grid.isAttachedToWindow && grid.adapter === probe)
                    if (remaining > 2) grid.scrollListBy(delta)
                    if (--remaining > 0) grid.postOnAnimation(this) else done.countDown()
                } catch (failure: Throwable) {
                    error = failure
                    done.countDown()
                }
            }
        }
        onMain { grid.postOnAnimation(next) }
        try {
            check(done.await(10, TimeUnit.SECONDS)) { "Grid animation callbacks timed out" }
            error?.let { throw it }
        } finally {
            onMain { grid.removeCallbacks(next) }
        }
    }
}
