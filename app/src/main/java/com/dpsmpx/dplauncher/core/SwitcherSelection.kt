// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** A gesture must travel after opening the panel. Only a visibly highlighted
 * target may be released, even when an asynchronous list replaces a row. */
internal class SwitcherSelection<T : Any>(private val slop: Float) {
    private var anchorX = 0f
    private var anchorY = 0f
    private var moved = false
    private var drawn: T? = null
    var selected: T? = null
        private set

    fun reset(x: Float, y: Float) {
        anchorX = x
        anchorY = y
        moved = false
        selected = null
        drawn = null
    }

    fun move(x: Float, y: Float, target: T?) {
        if (x.isFinite() && y.isFinite()) {
            val dx = x - anchorX
            val dy = y - anchorY
            if (dx * dx + dy * dy >= slop * slop) moved = true
        } else moved = false
        val next = if (moved) target else null
        if (selected !== next) drawn = null
        selected = next
    }

    fun presented() { drawn = selected }

    fun release(hit: T?): T? = hit?.takeIf { it === drawn && it === selected }
}
