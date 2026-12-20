// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.os.Debug
import android.os.SystemClock

/** One first catalog render. No per-cell timers or retained views. The grid
 * interval ends before asynchronous layout, drawing and frame presentation. */
internal class DesktopRenderTiming {
    private var startNs=0L
    private var cpuStartNs=0L
    private var rootNs=0L
    private var layoutNs=0L
    private var slotsNs=0L
    private var gridNs=0L
    private var endNs=0L
    private var cpuUs=-1L
    private var kind="unknown"

    fun start(){
        startNs=SystemClock.elapsedRealtimeNanos()
        cpuStartNs=Debug.threadCpuTimeNanos()
    }
    fun rootReady(){rootNs=SystemClock.elapsedRealtimeNanos()}
    fun layoutReady(){layoutNs=SystemClock.elapsedRealtimeNanos()}
    fun slotsReady(grid:String){
        kind=grid
        slotsNs=SystemClock.elapsedRealtimeNanos()
    }
    fun gridReady(){gridNs=SystemClock.elapsedRealtimeNanos()}
    fun finish(){
        val cpuEndNs=Debug.threadCpuTimeNanos()
        endNs=SystemClock.elapsedRealtimeNanos()
        if(cpuStartNs>=0&&cpuEndNs>=cpuStartNs)cpuUs=(cpuEndNs-cpuStartNs)/1000
    }

    // Subtract rounded boundaries, so the five intervals sum to the total.
    fun record():String{
        fun us(ns:Long)=(ns-startNs)/1000
        return "desktop_render_v1 grid=$kind root_us=${us(rootNs)} layout_us=${us(layoutNs)-us(rootNs)} "+
            "slots_us=${us(slotsNs)-us(layoutNs)} grid_us=${us(gridNs)-us(slotsNs)} "+
            "finish_us=${us(endNs)-us(gridNs)} total_us=${us(endNs)} cpu_us=$cpuUs"
    }
}
