// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.view.FrameMetrics
import android.view.Window
import androidx.test.platform.app.InstrumentationRegistry
import java.io.Closeable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Test-only bounded observer. No frame timing gate or production instrumentation. */
internal class WindowFrameProbe(private val window:Window,private val scenario:String):Closeable{
    private val inst=InstrumentationRegistry.getInstrumentation()
    private val worker=HandlerThread("DP-frame-probe").apply{start()}
    private val handler=Handler(worker.looper)
    private val lock=Any()
    private val samples=LongArray(256)
    private var size=0
    private var received=0L
    private var dropped=0L
    private var invalid=0L
    private var overflow=0L
    private var firstDraw=0L
    private var closed=false
    private var startedNs=0L
    private val listener=Window.OnFrameMetricsAvailableListener{_,metrics,missed->
        synchronized(lock){
            received++
            dropped+=missed.coerceAtLeast(0)
            if(metrics.getMetric(FrameMetrics.FIRST_DRAW_FRAME)==1L)firstDraw++
            val total=metrics.getMetric(FrameMetrics.TOTAL_DURATION)
            if(total<=0||total==Long.MAX_VALUE)invalid++
            else if(size==samples.size)overflow++
            else samples[size++]=total
        }
    }
    init{
        try{inst.runOnMainSync{
            startedNs=SystemClock.elapsedRealtimeNanos()
            window.addOnFrameMetricsAvailableListener(listener,handler)
        }}
        catch(e:Throwable){worker.quitSafely();throw e}
    }
    override fun close(){
        if(closed)return
        closed=true
        try{
            var stoppedNs=0L
            inst.runOnMainSync{
                window.removeOnFrameMetricsAvailableListener(listener)
                stoppedNs=SystemClock.elapsedRealtimeNanos()
            }
            val barrier=CountDownLatch(1)
            val drained=handler.post{barrier.countDown()}&&barrier.await(2,TimeUnit.SECONDS)
            synchronized(lock){
                val raw=samples.take(size).joinToString(",")
                android.util.Log.i("DPWindowFrames","DP_WINDOW_FRAMES scenario=$scenario received=$received dropped=$dropped invalid=$invalid overflow=$overflow first_draw=$firstDraw drained=$drained samples_ns=$raw")
                android.util.Log.i("DPWindowFrames","DP_WINDOW_INTERVAL scenario=$scenario elapsed_ns=${(stoppedNs-startedNs).coerceAtLeast(0)}")
            }
        }finally{worker.quitSafely();worker.join(2000)}
    }
}
