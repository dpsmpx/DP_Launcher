// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

/** All mutable fields belong to the main thread. Each scan has its own clocks. */
internal class LoadingFrame(private val startMs: Long, private val startCpuNs: Long) {
    private var preMs = -1L
    private var preCpuNs = -1L
    private var workerMs = -1L
    private var entryMs = -1L
    private var entryCpuNs = -1L
    private var processMs = -1L
    private var reused = false

    fun beforeDraw(nowMs: Long, cpuNs: Long) {
        if (preMs >= 0 || entryMs >= 0) return
        preMs = nowMs
        preCpuNs = cpuNs
    }

    fun rootReused() { reused = true }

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
        if (preMs >= 0 && preMs !in startMs..entryMs) return null
        val state = if (preMs < 0) "unseen" else "allowed"
        val preOffset = if (preMs < 0) -1L else preMs - startMs
        val tail = if (preCpuNs >= startCpuNs) cpuUs(preCpuNs) else -1L
        return "loading_frame_v1 state=$state reused=${if (reused) 1 else 0} worker_offset_ms=${workerMs-startMs} "+
            "pre_offset_ms=$preOffset dispatch_ms=${entryMs-workerMs} "+
            "main_cpu_us=${cpuUs(startCpuNs)} pre_to_entry_cpu_us=$tail dispatch_process_cpu_ms=$processMs"
    }
}
