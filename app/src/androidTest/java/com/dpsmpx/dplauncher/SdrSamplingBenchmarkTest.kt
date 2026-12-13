// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dpsmpx.dplauncher.core.SdrYuvRgb
import com.dpsmpx.dplauncher.core.ShortVideoPolicy
import com.dpsmpx.dplauncher.core.Yuv420FrameSampler
import java.nio.ByteBuffer
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Controlled same-process comparison of the former pixel loop and current sampler.
 * Synthetic buffers, not decoding/encoding throughput or physical battery usage.
 */
@RunWith(AndroidJUnit4::class)
class SdrSamplingBenchmarkTest{
    @Test fun compareExactPixelsAndReportElapsedAndThreadCpu(){
        val w=1280;val h=720
        val sourceW=1280;val sourceH=720
        val yStride=sourceW+16
        val uvStride=sourceW+16
        fun buffer(size:Int,seed:Int):ByteBuffer=ByteBuffer.allocateDirect(size).apply{
            for(i in 0 until size)put(i,((i*37+seed+i/17) and 255).toByte())
        }
        val y=buffer(yStride*sourceH,7)
        val u=buffer(uvStride*(sourceH/2),23)
        val v=buffer(uvStride*(sourceH/2),89)
        val yp=Yuv420FrameSampler.Plane(y,yStride,1)
        val up=Yuv420FrameSampler.Plane(u,uvStride,2)
        val vp=Yuv420FrameSampler.Plane(v,uvStride,2)
        val color=SdrYuvRgb(1,false)
        val reference=IntArray(w*h)
        val current=IntArray(w*h)
        val direct=IntArray(w*h)
        fun baseline(){
            for(row in 0 until h){
                val sy=(row.toLong()*sourceH/h).toInt()
                for(col in 0 until w){
                    val sx=(col.toLong()*sourceW/w).toInt()
                    reference[row*w+col]=ShortVideoPolicy.yuvToRgb(y.get(sy*yStride+sx).toInt() and 255,
                        u.get(sy/2*uvStride+sx/2*2).toInt() and 255,v.get(sy/2*uvStride+sx/2*2).toInt() and 255,1,false)
                }
            }
        }
        fun previous(){
            Yuv420FrameSampler.render(yp,up,vp,0,0,sourceW,sourceH,w,h,direct,color,bulkRows=false){}
        }
        fun optimized(){
            Yuv420FrameSampler.render(yp,up,vp,0,0,sourceW,sourceH,w,h,current,color){}
        }
        fun measure(label:String,pass:Int,block:()->Unit){
            val start=SystemClock.elapsedRealtimeNanos()
            val cpu=SystemClock.currentThreadTimeMillis()
            block()
            Log.i("DPMediaQA","DP_SDR_SAMPLE mode=$label pass=$pass pixels=${w*h} wall_ns=${SystemClock.elapsedRealtimeNanos()-start} thread_cpu_ms=${SystemClock.currentThreadTimeMillis()-cpu}")
        }
        baseline();previous();optimized()
        assertArrayEquals(reference,direct);assertArrayEquals(reference,current)
        val modes=listOf("reference" to ::baseline,"direct" to ::previous,"bulk" to ::optimized)
        repeat(3){pass->
            for(i in modes.indices){
                val (label,block)=modes[(pass+i)%modes.size]
                measure(label,pass,block)
            }
            assertArrayEquals("Direct pass $pass",reference,direct)
            assertArrayEquals("Bulk pass $pass",reference,current)
        }
        assertEquals(0,y.position());assertEquals(0,u.position());assertEquals(0,v.position())
        Log.i("DPMediaQA","DP_SDR_SAMPLE_PASS pixels=${w*h} passes=3 exact=true modes=reference,direct,bulk")
    }
}
