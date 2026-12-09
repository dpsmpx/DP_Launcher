// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** Bounded process-local diagnostic samples, not a persistent analytics store. */
class PerfSamples(private val capacity:Int=64){
    init{require(capacity in 1..1024)}
    data class Summary(val count:Int,val median:Long,val p95:Long,val maximum:Long)
    private val samples=ArrayDeque<Long>()
    fun add(ms:Long){
        if(samples.size==capacity)samples.removeFirst()
        samples.addLast(ms.coerceAtLeast(0))
    }
    fun summary():Summary?{
        if(samples.isEmpty())return null
        val s=samples.sorted()
        fun percentile(p:Int)=s[((s.size*p+99)/100-1).coerceIn(0,s.lastIndex)]
        return Summary(s.size,percentile(50),percentile(95),s.last())
    }
    fun clear(){samples.clear()}
}

/** UI-thread, process-local animated onDraw timing; not display presentation FPS. */
internal class FrameTiming{
    val work=PerfSamples(120)
    private val intervals=LongArray(120)
    private var size=0
    private var next=0
    private var total=0L
    private var previous:Long?=null
    fun record(startMs:Long,workMs:Long,animated:Boolean){
        if(!animated){pause();return}
        work.add(workMs)
        previous?.let{last->
            if(startMs>last){
                val delta=startMs-last
                if(size==intervals.size)total-=intervals[next] else size++
                intervals[next]=delta;total+=delta
                next=(next+1)%intervals.size
            }
        }
        previous=startMs
    }
    fun pause(){previous=null}
    fun fps():Double?=if(size==0||total<=0)null else size*1000.0/total
    fun clear(){pause();work.clear();size=0;next=0;total=0}
}
