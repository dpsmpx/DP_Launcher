// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

/** Successful first publication only. All elapsed boundaries use elapsedRealtime.
 * CPU intervals are thread-local. Never subtract a worker clock from a UI clock. */
internal class CatalogStartupTiming(
    scanStart: Long, workerStart: Long, workerEnd: Long, uiEntered: Long,
    reconcileStart: Long, private val labelCpuNs: Long?,
    private val reconcileCpuStart: Long, private val reconcileCpuEnd: Long
) {
    private val scheduleMs = workerStart - scanStart
    private val dispatchMs = uiEntered - workerEnd
    private val prepareMs = reconcileStart - uiEntered
    private val ordered = scanStart >= 0 && workerStart >= scanStart && workerEnd >= workerStart &&
        uiEntered >= workerEnd && reconcileStart >= uiEntered
    private var renderEndMs: Long? = null

    fun rendered(atMs: Long) { renderEndMs = atMs }
    fun rootReplaced() { renderEndMs = null }

    fun record(readyAtMs: Long): String? {
        if (!ordered) return null
        val labels = labelCpuNs?.takeIf { it >= 0 }?.div(1000) ?: -1L
        val reconcile = if (reconcileCpuStart >= 0 && reconcileCpuEnd >= reconcileCpuStart)
            (reconcileCpuEnd - reconcileCpuStart) / 1000 else -1L
        val tail = renderEndMs?.takeIf { it in 0..readyAtMs }?.let { readyAtMs - it } ?: -1L
        return "catalog_start_v1 schedule_ms=$scheduleMs dispatch_ms=$dispatchMs prepare_ms=$prepareMs "+
            "labels_cpu_us=$labels reconcile_cpu_us=$reconcile predraw_tail_ms=$tail"
    }
}
