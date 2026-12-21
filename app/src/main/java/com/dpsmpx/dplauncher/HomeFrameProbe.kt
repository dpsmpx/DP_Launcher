// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.os.Build
import android.os.Handler
import android.os.SystemClock
import android.util.Log
import android.view.Choreographer
import android.view.FrameMetrics
import android.view.View
import android.view.ViewTreeObserver
import android.view.Window

/** One debug HOME publication. All callbacks share the UI thread. The window
 * may still be reporting a previous frame when the new desktop is ready. */
internal class HomeFrameProbe(
    private val window: Window,
    private val root: View,
    private val handler: Handler,
    private val createdMs: Long,
    private val log: (String) -> Unit = { Log.i("DPLauncherPerf", it) },
    private val folders: FolderArtworkCache? = null,
    private val current: () -> Boolean
) {
    // A fast catalog can finish before the first window attachment. Android
    // transfers the floating tree's listeners when the decor attaches. Pin
    // the live observer at pre-draw, then reject all subsequent replacements.
    private lateinit var observer: ViewTreeObserver
    private val clock = Choreographer.getInstance()
    private var frameNs = 0L
    private var preNs = 0L
    private var drawNs = 0L
    private var readyMs = -1L
    private var closed = false
    private var drawing = false
    private var drawReported = false
    private var metricsAttached = false
    private var awaitingCommit = false

    // Request just the frame already scheduled by the desktop layout. Expire
    // its identity at the end of that traversal if pre-draw was postponed.
    private val expire = Runnable { if (preNs == 0L) frameNs = 0L }
    private val tick = Choreographer.FrameCallback { stamp ->
        if (!closed && preNs == 0L) {
            frameNs = stamp
            handler.post(expire)
        }
    }

    private fun active() = !closed && ::observer.isInitialized && root.isAttachedToWindow && observer.isAlive &&
        root.viewTreeObserver === observer && current()

    private val draw = ViewTreeObserver.OnDrawListener {
        if (drawNs == 0L && active()) {
            drawNs = System.nanoTime()
            folders?.beginFrame()
        }
    }

    private val commit = Runnable {
        val nowNs = System.nanoTime()
        val nowMs = SystemClock.elapsedRealtime()
        awaitingCommit = false
        if (active()) {
            log("home_commit_v1 ready_ms=$readyMs callback_ms=${nowMs - createdMs}")
            if (drawNs > 0) log("home_callback_v1 ready_ms=$readyMs vsync_ns=$frameNs callback_ns=$nowNs")
        }
    }

    private val metrics = Window.OnFrameMetricsAvailableListener { source, frame, drops ->
        if (metricsAttached && drawNs > 0 && source === window && active() &&
            frame.getMetric(FrameMetrics.VSYNC_TIMESTAMP) == frameNs) {
            val gpu = if (Build.VERSION.SDK_INT >= 31) frame.getMetric(FrameMetrics.GPU_DURATION) else -1L
            log("home_frame_v1 ready_ms=$readyMs vsync_ns=$frameNs " +
                "intended_ns=${frame.getMetric(FrameMetrics.INTENDED_VSYNC_TIMESTAMP)} " +
                "total_ns=${frame.getMetric(FrameMetrics.TOTAL_DURATION)} " +
                "draw_ns=${frame.getMetric(FrameMetrics.DRAW_DURATION)} " +
                "sync_ns=${frame.getMetric(FrameMetrics.SYNC_DURATION)} " +
                "issue_ns=${frame.getMetric(FrameMetrics.COMMAND_ISSUE_DURATION)} " +
                "swap_ns=${frame.getMetric(FrameMetrics.SWAP_BUFFERS_DURATION)} " +
                "gpu_ns=$gpu drops=$drops")
            handler.post { removeMetrics() }
        }
    }

    private val timeout = Runnable { close() }
    private val afterTraversal = Runnable {
        // Removing a draw listener during dispatch is not allowed.
        removeDraw()
        reportDraw()
        if (drawNs == 0L || !active()) removeMetrics()
    }

    // A viewport correction can replace the root between onDraw and the
    // posted cleanup. Preserve the observation made on the live root once.
    private fun reportDraw() {
        if (drawNs == 0L || drawReported) return
        drawReported = true
        val art = folders?.endFrame()
        log("home_draw_v1 ready_ms=$readyMs vsync_ns=$frameNs pre_ns=$preNs draw_ns=$drawNs")
        if (art != null) {
            log("home_folders_v1 ready_ms=$readyMs vsync_ns=$frameNs builds=${art.builds} " +
                "hits=${art.hits} direct=${art.direct} bytes=${art.bytes} build_us=${art.buildNs / 1000}")
        }
    }

    init {
        clock.postFrameCallback(tick)
        handler.postDelayed(timeout, 5_000)
    }

    fun ready(elapsedMs: Long, stampNs: Long) {
        if (preNs != 0L || closed || !root.isAttachedToWindow) return
        observer = root.viewTreeObserver
        if (!active()) return
        readyMs = elapsedMs
        preNs = stampNs
        if (frameNs !in 1L..preNs) frameNs = 0
        observer.addOnDrawListener(draw)
        drawing = true
        handler.post(afterTraversal)
        if (!root.isHardwareAccelerated) return
        if (Build.VERSION.SDK_INT >= 29) {
            observer.registerFrameCommitCallback(commit)
            awaitingCommit = true
        }
        if (frameNs > 0L) {
            // Some window implementations have no metrics observer. Keep the
            // independent draw/commit records even when registration fails.
            try {
                window.addOnFrameMetricsAvailableListener(metrics, handler)
                metricsAttached = true
            } catch (_: IllegalStateException) {
                log("home_metrics_unavailable ready_ms=$readyMs")
            }
        }
    }

    private fun removeDraw() {
        if (drawing && observer.isAlive) observer.removeOnDrawListener(draw)
        drawing = false
    }

    private fun removeMetrics() {
        if (!metricsAttached) return
        metricsAttached = false
        // A detached decor can already have discarded its renderer.
        try {
            window.removeOnFrameMetricsAvailableListener(metrics)
        } catch (_: IllegalArgumentException) {
            log("home_metrics_detached ready_ms=$readyMs")
        }
    }

    fun close() {
        if (closed) return
        closed = true
        reportDraw()
        handler.removeCallbacks(timeout)
        handler.removeCallbacks(expire)
        handler.removeCallbacks(afterTraversal)
        clock.removeFrameCallback(tick)
        removeDraw()
        removeMetrics()
        if (Build.VERSION.SDK_INT >= 29 && awaitingCommit && observer.isAlive) {
            observer.unregisterFrameCommitCallback(commit)
        }
    }
}
