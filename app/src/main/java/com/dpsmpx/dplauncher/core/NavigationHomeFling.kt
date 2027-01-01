// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import kotlin.math.abs

/** Short upward swipe, measured from actual input samples, never the main-thread clock.
 * This only supplements the normal distance threshold on release. */
internal class NavigationHomeFling(private val threshold: Float) {
    private val minimum = maxOf(24f,threshold * 3f / 5f)
    private var start = 0L
    private var previous = 0L
    private var lastAdvance = 0L
    private var left = 0f
    private var bottom = 0f
    private var peak = 0f
    private var lateral = 0f
    private var active = false

    fun begin(x: Float, y: Float, time: Long, enabled: Boolean) {
        active = enabled && time >= 0L && x.isFinite() && y.isFinite()
        start = time
        previous = time
        lastAdvance = time
        left = x
        bottom = y
        peak = 0f
        lateral = 0f
    }

    fun sample(x: Float, y: Float, time: Long): Boolean {
        if (!active) return false
        val up = bottom - y
        val elapsed = time - start
        if (!x.isFinite() || !y.isFinite() || time < previous || elapsed > 150L ||
            up >= threshold || peak - up > 6f) {
            active = false
            return false
        }
        previous = time
        lateral = maxOf(lateral,abs(x-left))
        if (up > peak) {
            peak = up
            lastAdvance = time
        }
        return elapsed >= 12L && time - lastAdvance <= 40L && up >= minimum &&
            up >= 2f * lateral && up * 1000f >= 600f * elapsed
    }
}
