// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.pm.LauncherActivityInfo
import android.os.Debug
import android.os.SystemClock
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.Assert.*

/** Experiment only. Resource caches may be warm; no change to production label policy.
 * Use the same primary activities and exact label strings, with at most two threads.
 */
internal object CatalogLabelTrial{
    private data class Chunk(val labels:List<String>,val cpuNs:Long?)
    private data class Sample(val labels:List<String>,val wallNs:Long,val cpuNs:Long?)
    private fun read(items:List<LauncherActivityInfo>):Chunk{
        val cpuStart=Debug.threadCpuTimeNanos()
        val values=items.map{info->
            check(!Thread.currentThread().isInterrupted)
            info.label.toString()
        }
        val end=Debug.threadCpuTimeNanos()
        return Chunk(values,if(cpuStart>=0&&end>=cpuStart)end-cpuStart else null)
    }
    fun compare(items:List<LauncherActivityInfo>,record:(Int,Int,Int,Long,Long?,Long)->Unit){
        require(items.size in 2..200)
        val pool=Executors.newFixedThreadPool(2)
        try{
            val middle=(items.size+1)/2
            val parts=listOf(items.subList(0,middle),items.subList(middle,items.size))
            fun sample(workers:Int):Sample{
                val start=SystemClock.elapsedRealtimeNanos()
                val chunks=if(workers==1)listOf(read(items))else{
                    val futures=pool.invokeAll(parts.map{part->Callable{read(part)}},30,TimeUnit.SECONDS)
                    futures.map{it.get()}
                }
                val elapsed=SystemClock.elapsedRealtimeNanos()-start
                val cpu=if(chunks.all{it.cpuNs!=null})chunks.sumOf{requireNotNull(it.cpuNs)}else null
                return Sample(chunks.flatMap{it.labels},elapsed,cpu)
            }
            // Two warm-ups, excluded. Exact equality checked after each timed pass.
            val reference=sample(1).labels
            assertEquals(reference,sample(2).labels)
            for((index,workers) in listOf(1,2,2,1).withIndex()){
                val result=sample(workers)
                assertEquals("Label strings/order changed",reference,result.labels)
                assertTrue(result.wallNs>0)
                record(index+1,workers,items.size,result.wallNs,result.cpuNs,Debug.getPss())
            }
        }finally{
            pool.shutdownNow()
            assertTrue("Label workers did not terminate",pool.awaitTermination(30,TimeUnit.SECONDS))
        }
    }
}
