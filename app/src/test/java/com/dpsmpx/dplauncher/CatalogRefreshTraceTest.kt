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
