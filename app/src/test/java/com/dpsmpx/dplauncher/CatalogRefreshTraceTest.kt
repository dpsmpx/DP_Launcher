// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import org.junit.Assert.*
import org.junit.Test

class CatalogRefreshTraceTest{
    @Test fun deliveredCallbacksAndTargetsAreDistinct(){
        val trace=CatalogRefreshTrace(setOf("a","b"))
        trace.event(listOf("a","b","other"),true)
        trace.event(listOf("a"),false)
        val s=trace.snapshot()
        assertEquals(setOf("a","b"),s.observed)
        assertEquals(2L,s.callbacks)
        assertEquals(1L,s.eligible)
    }
    @Test fun snapshotsDoNotChangeWithLaterEvents(){
        val trace=CatalogRefreshTrace(setOf("a","b"))
        trace.event(listOf("a"),true)
        val first=trace.snapshot()
        trace.event(listOf("b"),true)
        trace.merged()
        assertEquals(setOf("a"),first.observed)
        assertEquals(0L,first.merged)
        assertEquals(setOf("a","b"),trace.snapshot().observed)
        assertEquals(1L,trace.snapshot().merged)
    }
    @Test fun preScanCancellationIsNotCountedAsPlatformQuery(){
        val trace=CatalogRefreshTrace(emptySet())
        trace.attempt();trace.preScanSkipped();trace.earlyAborted();trace.discarded()
        trace.workerCompleted(2000L,4000L)
        trace.attempt();trace.scan();trace.metadataStarted();trace.metadataCompleted();trace.published()
        trace.workerCompleted(3000L,9000L)
        val s=trace.snapshot()
        assertEquals(2L,s.attempts)
        assertEquals(1L,s.preScanSkipped)
        assertEquals(1L,s.scans)
        assertEquals(s.attempts,s.published+s.discarded)
        assertEquals(s.attempts,s.scans+s.preScanSkipped)
        assertEquals(2L,s.cpuSamples)
        assertEquals(5000L,s.workerCpuNs)
        assertEquals(13000L,s.workerWallNs)
    }
    @Test fun unavailableCpuClockIsNotAZeroCpuSample(){
        val trace=CatalogRefreshTrace(emptySet())
        trace.attempt();trace.workerCompleted(null,1000L)
        val s=trace.snapshot()
        assertEquals(0L,s.cpuSamples)
        assertEquals(0L,s.workerCpuNs)
        assertEquals(1000L,s.workerWallNs)
    }
    @Test fun obsoleteWorkCanSkipOrAbortMetadata(){
        val trace=CatalogRefreshTrace(emptySet())
        trace.scan();trace.earlyAborted();trace.discarded()
        trace.scan();trace.metadataStarted();trace.earlyAborted();trace.discarded()
        trace.scan();trace.metadataStarted();trace.metadataCompleted();trace.published()
        val s=trace.snapshot()
        assertEquals(3L,s.scans)
        assertEquals(2L,s.metadataStarted)
        assertEquals(1L,s.metadataCompleted)
        assertEquals(2L,s.earlyAborted)
        assertEquals(s.scans,s.discarded+s.published)
    }
    @Test fun actualScanStartsAreCountedAcrossThreads(){
        val trace=CatalogRefreshTrace(emptySet())
        val workers=List(4){Thread{repeat(100){trace.scan()}}}
        workers.forEach{it.start()}
        workers.forEach{it.join()}
        repeat(399){trace.discarded()}
        trace.published()
        val s=trace.snapshot()
        assertEquals(400L,s.scans)
        assertEquals(s.scans,s.discarded+s.published)
    }
}
