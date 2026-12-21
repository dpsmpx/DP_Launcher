// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

/** Debug-only, on the main thread. Deferred requests that did not start work
 * are deliberately excluded. Only the successful scan owns catalog_start_v1. */
internal class CatalogAttempts(private val createdMs: Long) {
    enum class Discard { STALE, GESTURE, INACTIVE, FAILURE }

    private val counts = IntArray(Discard.entries.size)
    private var first = -1L
    private var last = -1L
    private var attempts = 0
    private var pending = false
    private var valid = true

    fun start(atMs: Long) {
        if (pending || atMs < createdMs || atMs < last) valid = false
        if (attempts == 0) first = atMs
        last = atMs
        attempts++
        pending = true
    }

    fun discard(reason: Discard) {
        if (!pending) valid = false
        counts[reason.ordinal]++
        pending = false
    }

    fun record(readyMs: Long): String? {
        if (!valid || !pending || attempts != counts.sum() + 1 ||
            createdMs < 0 || last - createdMs > readyMs) return null
        return "catalog_attempts_v1 ready_ms=$readyMs attempts=$attempts " +
            "first_ms=${first - createdMs} last_ms=${last - createdMs} " +
            "stale=${counts[Discard.STALE.ordinal]} gesture=${counts[Discard.GESTURE.ordinal]} " +
            "inactive=${counts[Discard.INACTIVE.ordinal]} failure=${counts[Discard.FAILURE.ordinal]}"
    }
}
