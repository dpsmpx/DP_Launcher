// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import java.util.concurrent.atomic.AtomicLong

/** Optional in-memory test probe. All fields except scan invocation count
 * are written/read on the main thread. No application names are logged. */
internal class CatalogRefreshTrace(private val targets:Set<String>){
    private val observed=mutableSetOf<String>()
    private var callbacks=0L
    private var eligible=0L
    private var merged=0L
    private val scans=AtomicLong()
    private var published=0L
    private var discarded=0L
    fun event(packages:List<String>,canBatch:Boolean){
        callbacks++
        if(canBatch)eligible++
        for(pkg in packages)if(pkg in targets)observed.add(pkg)
    }
    fun merged(){merged++}
    fun scan(){scans.incrementAndGet()}
    fun published(){published++}
    fun discarded(){discarded++}
    data class Snapshot(val observed:Set<String>,val callbacks:Long,val eligible:Long,
        val merged:Long,val scans:Long,val published:Long,val discarded:Long)
    fun snapshot()=Snapshot(observed.toSet(),callbacks,eligible,merged,scans.get(),published,discarded)
}
