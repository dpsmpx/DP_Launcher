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
