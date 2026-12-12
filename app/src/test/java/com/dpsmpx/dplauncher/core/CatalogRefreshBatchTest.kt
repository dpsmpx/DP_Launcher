// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class CatalogRefreshBatchTest{
    @Test fun singleEventHasQuietDeadline(){
        val batch=CatalogRefreshBatch()
        assertEquals(1240L,batch.offer(1000))
        assertFalse(batch.consumeIfDue(1239))
        assertEquals(1240L,batch.deadline)
        assertTrue(batch.consumeIfDue(1240))
        assertNull(batch.deadline)
        assertFalse(batch.consumeIfDue(1241))
    }
    @Test fun burstExtendsQuietWindowWithoutStartingAnotherBatch(){
        val batch=CatalogRefreshBatch()
        assertEquals(240L,batch.offer(0))
        assertEquals(280L,batch.offer(40))
        assertEquals(320L,batch.offer(80))
        assertFalse(batch.consumeIfDue(319))
        assertTrue(batch.consumeIfDue(320))
        assertEquals(561L,batch.offer(321))
    }
    @Test fun continuousEventsCannotPostponeHardDeadline(){
        val batch=CatalogRefreshBatch()
        for(now in 0L..490L step 10){
            assertEquals(minOf(now+240,500),batch.offer(now))
            assertFalse(batch.consumeIfDue(now))
        }
        assertEquals(500L,batch.offer(500))
        assertTrue(batch.consumeIfDue(500))
        assertEquals(741L,batch.offer(501))
    }
    @Test fun immediateRefreshCancelsOutstandingBatchAndStartsFresh(){
        val batch=CatalogRefreshBatch()
        batch.offer(0);batch.offer(70)
        batch.clear()
        assertNull(batch.deadline)
        assertFalse(batch.consumeIfDue(190))
        assertEquals(330L,batch.offer(90))
        assertFalse(batch.consumeIfDue(190))
        assertTrue(batch.consumeIfDue(330))
    }
    @Test fun lateHandlerConsumesOnce(){
        val batch=CatalogRefreshBatch()
        batch.offer(100)
        assertTrue(batch.consumeIfDue(800))
        assertFalse(batch.consumeIfDue(801))
    }
    @Test fun customEqualWindowsAreBounded(){
        val batch=CatalogRefreshBatch(20,20)
        assertEquals(30L,batch.offer(10))
        assertEquals(30L,batch.offer(29))
        assertTrue(batch.consumeIfDue(30))
    }
    @Test fun clearIsIdempotent(){
        val batch=CatalogRefreshBatch()
        batch.clear();batch.clear()
        assertFalse(batch.consumeIfDue(0))
        assertEquals(240L,batch.offer(0))
    }
    @Test fun slowerPackageCallbacksStillCoalesce(){
        val batch=CatalogRefreshBatch()
        assertEquals(240L,batch.offer(0))
        assertEquals(420L,batch.offer(180))
        assertEquals(500L,batch.offer(360))
        assertFalse(batch.consumeIfDue(499))
        assertTrue(batch.consumeIfDue(500))
        assertEquals(780L,batch.offer(540))
    }
    @Test fun deferredImmediateRequestOutranksNewBatch(){
        val batch=CatalogRefreshBatch()
        batch.deferRefresh()
        assertTrue(batch.hasDeferredRefresh)
        batch.offer(100)
        assertTrue(batch.restartAfterStale())
        assertFalse(batch.hasDeferredRefresh)
        // The caller starts refresh immediately and clears its timer.
        batch.clear()
        assertNull(batch.deadline)
    }
    @Test fun staleWorkerWithoutDeferredRequestWaitsForNewBatch(){
        val batch=CatalogRefreshBatch()
        batch.offer(100)
        assertFalse(batch.restartAfterStale())
        assertEquals(340L,batch.deadline)
        assertFalse(batch.hasDeferredRefresh)
        assertTrue(batch.consumeIfDue(340))
        assertTrue(batch.restartAfterStale())
    }
    @Test fun timerClearDoesNotEraseDeferredRefresh(){
        val batch=CatalogRefreshBatch()
        batch.offer(0)
        batch.deferRefresh()
        batch.clear()
        assertTrue(batch.hasDeferredRefresh)
        assertTrue(batch.consumeDeferredRefresh())
        assertFalse(batch.consumeDeferredRefresh())
    }
    @Test fun newWorkerConsumesDeferredRequestExactlyOnce(){
        val batch=CatalogRefreshBatch()
        repeat(5){batch.deferRefresh()}
        assertTrue(batch.consumeDeferredRefresh())
        assertFalse(batch.hasDeferredRefresh)
        batch.offer(200)
        assertFalse(batch.restartAfterStale())
    }
    @Test fun invalidWindowsRejected(){
        for((quiet,max) in listOf(0L to 500L,120L to 119L,-1L to 10L)){
            try{CatalogRefreshBatch(quiet,max);fail("Invalid bounds accepted")}
            catch(_:IllegalArgumentException){}
        }
    }
}
