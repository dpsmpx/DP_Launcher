// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import org.junit.Assert.*
import org.junit.Test

class CatalogAttemptsTest {
    @Test fun noObservationUntilWorkStarts() {
        assertNull(CatalogAttempts(100).record(20))
    }

    @Test fun firstScanKeepsZeroAndUsesActivityClock() {
        val history = CatalogAttempts(100)
        history.start(100)
        assertEquals("catalog_attempts_v1 ready_ms=20 attempts=1 first_ms=0 last_ms=0 " +
            "stale=0 gesture=0 inactive=0 failure=0", history.record(20))
    }

    @Test fun onlySuccessfulAttemptMayOwnPublication() {
        val history = CatalogAttempts(100)
        history.start(110)
        history.discard(CatalogAttempts.Discard.STALE)
        assertNull(history.record(20))
        history.start(111)
        assertTrue(history.record(15)!!.contains("attempts=2 first_ms=10 last_ms=11 stale=1"))
    }

    @Test fun recordsRepeatedInvalidationAndDistinctDiscardReasons() {
        val history = CatalogAttempts(500)
        val reasons = listOf(CatalogAttempts.Discard.STALE, CatalogAttempts.Discard.INACTIVE,
            CatalogAttempts.Discard.STALE, CatalogAttempts.Discard.GESTURE, CatalogAttempts.Discard.FAILURE)
        for ((i, reason) in reasons.withIndex()) {
            history.start(505L + i)
            history.discard(reason)
        }
        history.start(530)
        assertEquals("catalog_attempts_v1 ready_ms=80 attempts=6 first_ms=5 last_ms=30 " +
            "stale=2 gesture=1 inactive=1 failure=1", history.record(80))
    }

    @Test fun inconsistentClocksDoNotPublish() {
        for (start in listOf(99L, 131L)) {
            val history = CatalogAttempts(100)
            history.start(start)
            assertNull(history.record(30))
        }
        val retry = CatalogAttempts(100)
        retry.start(110)
        retry.discard(CatalogAttempts.Discard.FAILURE)
        retry.start(109)
        assertNull(retry.record(40))
    }

    @Test fun overlappingAndDoubleDiscardAreAmbiguous() {
        val overlapping = CatalogAttempts(0)
        overlapping.start(3)
        overlapping.start(4)
        assertNull(overlapping.record(8))
        val orphan = CatalogAttempts(0)
        orphan.start(1)
        repeat(2) { orphan.discard(CatalogAttempts.Discard.GESTURE) }
        orphan.start(5)
        assertNull(orphan.record(10))
    }
}
