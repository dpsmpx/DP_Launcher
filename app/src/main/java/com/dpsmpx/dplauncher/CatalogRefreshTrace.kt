// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import java.util.concurrent.atomic.AtomicLong

/** Optional in-memory test probe. All non-atomic counters
 * are written/read on the main thread. No application names are logged. */
internal class CatalogRefreshTrace(private val targets:Set<String>){
    private val observed=mutableSetOf<String>()
    private var callbacks=0L
    private var eligible=0L
    private var merged=0L
    private val attempts=AtomicLong()
    private val scans=AtomicLong()
    private val workerCpu=AtomicLong()
    private val workerWall=AtomicLong()
    private val cpuSamples=AtomicLong()
    private var preScanSkips=0L
    private val metadataStarts=AtomicLong()
    private val metadataCompletions=AtomicLong()
    private var earlyAborts=0L
    private var published=0L
    private var discarded=0L
    fun event(packages:List<String>,canBatch:Boolean){
        callbacks++
        if(canBatch)eligible++
        for(pkg in packages)if(pkg in targets)observed.add(pkg)
    }
    fun merged(){merged++}
    fun attempt(){attempts.incrementAndGet()}
    fun scan(){scans.incrementAndGet()}
    fun preScanSkipped(){preScanSkips++}
    fun workerCompleted(cpuNs:Long?,wallNs:Long){
        require(wallNs>=0)
        workerWall.addAndGet(wallNs)
        if(cpuNs!=null){require(cpuNs>=0);workerCpu.addAndGet(cpuNs);cpuSamples.incrementAndGet()}
    }
    fun metadataStarted(){metadataStarts.incrementAndGet()}
    fun metadataCompleted(){metadataCompletions.incrementAndGet()}
    fun earlyAborted(){earlyAborts++}
    fun published(){published++}
    fun discarded(){discarded++}
    data class Snapshot(val observed:Set<String>,val callbacks:Long,val eligible:Long,
        val merged:Long,val scans:Long,val published:Long,val discarded:Long,
        val metadataStarted:Long,val metadataCompleted:Long,val earlyAborted:Long,
        val attempts:Long,val preScanSkipped:Long,val cpuSamples:Long,val workerCpuNs:Long,val workerWallNs:Long)
    fun snapshot()=Snapshot(observed.toSet(),callbacks,eligible,merged,scans.get(),published,discarded,
        metadataStarts.get(),metadataCompletions.get(),earlyAborts,attempts.get(),preScanSkips,cpuSamples.get(),workerCpu.get(),workerWall.get())
}
