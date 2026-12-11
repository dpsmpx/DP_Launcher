// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class CatalogRefreshBatchTest{
    @Test fun singleEventHasQuietDeadline(){
        val batch=CatalogRefreshBatch()
        assertEquals(1120L,batch.offer(1000))
        assertFalse(batch.consumeIfDue(1119))
        assertEquals(1120L,batch.deadline)
        assertTrue(batch.consumeIfDue(1120))
        assertNull(batch.deadline)
        assertFalse(batch.consumeIfDue(1121))
    }
    @Test fun burstExtendsQuietWindowWithoutStartingAnotherBatch(){
        val batch=CatalogRefreshBatch()
        assertEquals(120L,batch.offer(0))
        assertEquals(160L,batch.offer(40))
        assertEquals(200L,batch.offer(80))
        assertFalse(batch.consumeIfDue(199))
        assertTrue(batch.consumeIfDue(200))
        assertEquals(321L,batch.offer(201))
    }
    @Test fun continuousEventsCannotPostponeHardDeadline(){
        val batch=CatalogRefreshBatch()
        for(now in 0L..490L step 10){
            assertEquals(minOf(now+120,500),batch.offer(now))
            assertFalse(batch.consumeIfDue(now))
        }
        assertEquals(500L,batch.offer(500))
        assertTrue(batch.consumeIfDue(500))
        assertEquals(621L,batch.offer(501))
    }
    @Test fun immediateRefreshCancelsOutstandingBatchAndStartsFresh(){
        val batch=CatalogRefreshBatch()
        batch.offer(0);batch.offer(70)
        batch.clear()
        assertNull(batch.deadline)
        assertFalse(batch.consumeIfDue(190))
        assertEquals(210L,batch.offer(90))
        assertFalse(batch.consumeIfDue(190))
        assertTrue(batch.consumeIfDue(210))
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
        assertEquals(120L,batch.offer(0))
    }
    @Test fun invalidWindowsRejected(){
        for((quiet,max) in listOf(0L to 500L,120L to 119L,-1L to 10L)){
            try{CatalogRefreshBatch(quiet,max);fail("Invalid bounds accepted")}
            catch(_:IllegalArgumentException){}
        }
    }
}
