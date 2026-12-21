// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.os.Debug
import android.os.SystemClock
import android.view.View
import android.view.ViewTreeObserver

/** Activity-scoped budget of one deferred placeholder draw, including retries. */
internal class LoadingPass {
    var frame: LoadingFrame? = null
        private set
    private var deferred = false

    fun start(epoch: Long, scanStart: Long) =
        LoadingFrame(epoch, scanStart, Debug.threadCpuTimeNanos()).also { frame = it }

    fun watch(host: View, current: () -> Boolean, eligible: (Long) -> Boolean) {
        val attempt = frame ?: return
        // The surface outlives root replacements. Remove the listener even
        // if a queued callback has already replaced the loading view.
        host.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                val live = host.viewTreeObserver
                if (live.isAlive) live.removeOnPreDrawListener(this)
                if (attempt !== frame || !current()) return true
                val mayDefer = !deferred && eligible(attempt.epoch)
                val draw = attempt.beforeDraw(SystemClock.elapsedRealtime(), Debug.threadCpuTimeNanos(), mayDefer)
                if (!draw) deferred = true
                return draw
            }
        })
    }
}
