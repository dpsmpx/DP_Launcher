// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.os.Debug
import android.os.SystemClock

internal interface RenderClock {
    fun elapsed():Long
    fun cpu():Long
}

private object UiRenderClock:RenderClock {
    override fun elapsed()=SystemClock.elapsedRealtimeNanos()
    override fun cpu()=Debug.threadCpuTimeNanos()
}

/** One first catalog render. No per-cell timers or retained views. The grid
 * interval ends before asynchronous layout, drawing and frame presentation. */
internal class DesktopRenderTiming(private val clock:RenderClock=UiRenderClock) {
    private var startNs=0L
    private var cpuStartNs=0L
    private var rootNs=0L
    private var layoutNs=0L
    private var slotsNs=0L
    private var gridNs=0L
    private var endNs=0L
    private var cpuUs=-1L
    private var kind="unknown"
    private val gridWall=LongArray(5)
    private val gridCpu=LongArray(5)
    private var gridMarks=0
    private var gridCpuValid=true

    fun start(){
        startNs=clock.elapsed()
        cpuStartNs=clock.cpu()
    }
    fun rootReady(){rootNs=clock.elapsed()}
    fun layoutReady(){layoutNs=clock.elapsed()}
    fun slotsReady(grid:String){
        kind=grid
        slotsNs=clock.elapsed()
        if(kind=="grid")mark(0,slotsNs)
    }
    fun gridCreated()=mark(1,clock.elapsed())
    fun gridConfigured()=mark(2,clock.elapsed())
    fun gridBound()=mark(3,clock.elapsed())
    fun gridReady(){
        gridNs=clock.elapsed()
        if(kind=="grid")mark(4,gridNs)
    }
    private fun mark(index:Int,ns:Long){
        if(gridMarks!=index||kind!="grid"||ns<slotsNs||(index>0&&ns<gridWall[index-1])){
            gridMarks=-1
            return
        }
        val cpu=clock.cpu()
        if(cpu<0||cpu<(if(index==0)cpuStartNs else gridCpu[index-1]))gridCpuValid=false
        gridWall[index]=ns
        gridCpu[index]=cpu
        gridMarks++
    }
    fun finish(){
        val cpuEndNs=clock.cpu()
        endNs=clock.elapsed()
        if(cpuStartNs>=0&&cpuEndNs>=cpuStartNs)cpuUs=(cpuEndNs-cpuStartNs)/1000
        if(cpuUs<0||cpuEndNs<gridCpu.last())gridCpuValid=false
    }

    // Both records share rounded boundaries. This makes the four inner
    // intervals add up to grid_us exactly even at sub-microsecond edges.
    private fun us(ns:Long)=(ns-startNs)/1000
    fun gridRecord():String?{
        if(gridMarks!=gridWall.size||endNs<gridNs)return null
        fun wall(i:Int)=us(gridWall[i])-us(gridWall[i-1])
        fun cpu(i:Int,from:Int=i-1)=if(gridCpuValid)
            (gridCpu[i]-cpuStartNs)/1000-(gridCpu[from]-cpuStartNs)/1000 else -1L
        return "desktop_grid_v1 construct_us=${wall(1)} configure_us=${wall(2)} "+
            "adapter_us=${wall(3)} attach_us=${wall(4)} "+
            "construct_cpu_us=${cpu(1)} configure_cpu_us=${cpu(2)} "+
            "adapter_cpu_us=${cpu(3)} attach_cpu_us=${cpu(4)} grid_cpu_us=${cpu(4,0)}"
    }

    fun record():String{
        return "desktop_render_v1 grid=$kind root_us=${us(rootNs)} layout_us=${us(layoutNs)-us(rootNs)} "+
            "slots_us=${us(slotsNs)-us(layoutNs)} grid_us=${us(gridNs)-us(slotsNs)} "+
            "finish_us=${us(endNs)-us(gridNs)} total_us=${us(endNs)} cpu_us=$cpuUs"
    }
}
