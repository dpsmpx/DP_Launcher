// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.view.FrameMetrics
import android.view.Window
import android.view.View
import android.view.ViewTreeObserver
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
    // Independent main-thread observation: a no-op refresh may require no draw at all.
    // These callbacks are not presented frames and must never force an invalidation.
    private val decor=window.decorView
    private var drawObserver:ViewTreeObserver?=null
    private var drawCount=0L
    private var stableDrawObservation=false
    private var drawListenerAttached=false
    private var attachListenerAttached=false
    private val onDraw=ViewTreeObserver.OnDrawListener{
        drawCount++
        if(!visibleDecor())stableDrawObservation=false
    }
    private val attachListener=object:View.OnAttachStateChangeListener{
        override fun onViewAttachedToWindow(v:View){stableDrawObservation=false}
        override fun onViewDetachedFromWindow(v:View){stableDrawObservation=false}
    }
    private fun visibleDecor()=decor.isAttachedToWindow&&decor.windowVisibility==View.VISIBLE&&
        decor.isShown&&decor.isHardwareAccelerated
    private fun stopDrawObservation(){
        val observer=drawObserver
        stableDrawObservation=stableDrawObservation&&drawListenerAttached&&visibleDecor()&&
            observer?.isAlive==true&&decor.viewTreeObserver===observer
        if(drawListenerAttached){
            if(observer?.isAlive==true)observer.removeOnDrawListener(onDraw)
            else if(decor.viewTreeObserver.isAlive)decor.viewTreeObserver.removeOnDrawListener(onDraw)
            drawListenerAttached=false
        }
        if(attachListenerAttached){
            decor.removeOnAttachStateChangeListener(attachListener)
            attachListenerAttached=false
        }
    }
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
            val observer=decor.viewTreeObserver
            drawObserver=observer
            stableDrawObservation=visibleDecor()&&observer.isAlive
            if(observer.isAlive){
                decor.addOnAttachStateChangeListener(attachListener)
                attachListenerAttached=true
                observer.addOnDrawListener(onDraw)
                drawListenerAttached=true
            }
            window.addOnFrameMetricsAvailableListener(listener,handler)
        }}
        catch(e:Throwable){
            try{inst.runOnMainSync{stopDrawObservation()}}finally{worker.quitSafely()}
            throw e
        }
    }
    override fun close(){
        if(closed)return
        closed=true
        try{
            var stoppedNs=0L
            inst.runOnMainSync{
                try{window.removeOnFrameMetricsAvailableListener(listener)}
                finally{stopDrawObservation()}
                stoppedNs=SystemClock.elapsedRealtimeNanos()
            }
            val barrier=CountDownLatch(1)
            val drained=handler.post{barrier.countDown()}&&barrier.await(2,TimeUnit.SECONDS)
            synchronized(lock){
                val raw=samples.take(size).joinToString(",")
                android.util.Log.i("DPWindowFrames","DP_WINDOW_FRAMES scenario=$scenario received=$received dropped=$dropped invalid=$invalid overflow=$overflow first_draw=$firstDraw drained=$drained samples_ns=$raw")
                android.util.Log.i("DPWindowFrames","DP_WINDOW_INTERVAL scenario=$scenario elapsed_ns=${(stoppedNs-startedNs).coerceAtLeast(0)}")
                android.util.Log.i("DPWindowFrames","DP_WINDOW_DRAW scenario=$scenario callbacks=$drawCount stable=$stableDrawObservation")
            }
        }finally{worker.quitSafely();worker.join(2000)}
    }
}
