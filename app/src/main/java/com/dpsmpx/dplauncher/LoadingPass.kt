// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.os.Debug
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver

/** The loading screen owns exactly one label. A different root, an additional
 * child or a changed screen invalidates that ownership permanently. */
internal class LoadingPass {
    var frame: LoadingFrame? = null
        private set
    private var label: View? = null

    fun start(scanStart: Long) =
        LoadingFrame(scanStart, Debug.threadCpuTimeNanos()).also { frame = it }

    fun watch(host: ViewGroup, container: ViewGroup, placeholder: View) {
        label = placeholder
        val attempt = frame ?: return
        host.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                val live = host.viewTreeObserver
                if (live.isAlive) live.removeOnPreDrawListener(this)
                if (attempt === frame && label === placeholder &&
                    container.parent === host && placeholder.parent === container) {
                    attempt.beforeDraw(SystemClock.elapsedRealtime(), Debug.threadCpuTimeNanos())
                }
                return true
            }
        })
    }

    fun consume(host: ViewGroup, container: ViewGroup, eligible: Boolean): Boolean {
        val placeholder = label ?: return false
        label = null
        if (!eligible || container.parent !== host || container.childCount != 1 ||
            container.getChildAt(0) !== placeholder) return false
        container.removeView(placeholder)
        frame?.rootReused()
        return true
    }
}
