// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

/** One initial scan. Only [postedAtMs] crosses threads, and only after the
 * normal UI callback has been queued. Never wait for the worker in pre-draw. */
internal class LoadingFrame(val epoch: Long, private val startMs: Long, private val startCpuNs: Long) {
    @Volatile private var postedAtMs = -1L
    private var state = "unseen"
    private var preMs = -1L
    private var preCpuNs = -1L
    private var workerMs = -1L
    private var entryMs = -1L
    private var entryCpuNs = -1L
    private var processMs = -1L

    fun callbackPosted(nowMs: Long) { postedAtMs = nowMs }

    /** Main thread. At most one drawing pass may be cancelled. A failed
     * publication must still be able to display the loading or error UI. */
    fun beforeDraw(nowMs: Long, cpuNs: Long, eligible: Boolean): Boolean {
        if (state != "unseen" || entryMs >= 0) return true
        preMs = nowMs
        preCpuNs = cpuNs
        val defer = eligible && postedAtMs in startMs..nowMs
        state = if (defer) "deferred" else "allowed"
        return !defer
    }

    fun entered(workerEnd: Long, entered: Long, cpuNs: Long, processBefore: Long, processAfter: Long) {
        workerMs = workerEnd
        entryMs = entered
        entryCpuNs = cpuNs
        if (processBefore >= 0 && processAfter >= processBefore) processMs = processAfter - processBefore
    }

    // Both thread CPU readings are taken on the main thread. Process CPU
    // covers all threads during dispatch and may exceed elapsed time.
    private fun cpuUs(from: Long) =
        if (from >= 0 && entryCpuNs >= from) (entryCpuNs - from) / 1000 else -1L

    fun record(): String? {
        if (startMs < 0 || workerMs < startMs || entryMs < workerMs) return null
        if (state != "unseen" && preMs !in startMs..entryMs) return null
        if (state == "deferred" && preMs < workerMs) return null
        val preOffset = if (state == "unseen") -1L else preMs - startMs
        val tail = if (preCpuNs >= startCpuNs) cpuUs(preCpuNs) else -1L
        return "loading_frame_v1 state=$state worker_offset_ms=${workerMs-startMs} "+
            "pre_offset_ms=$preOffset dispatch_ms=${entryMs-workerMs} "+
            "main_cpu_us=${cpuUs(startCpuNs)} pre_to_entry_cpu_us=$tail dispatch_process_cpu_ms=$processMs"
    }
}
