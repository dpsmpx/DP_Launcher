// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch

class CatalogScanEpochTest{
    @Test fun currentSnapshotCanPassSeveralCheckpoints(){
        val epoch=CatalogScanEpoch()
        val token=epoch.capture()
        repeat(5){epoch.requireCurrent(token)}
        assertTrue(epoch.isCurrent(token))
    }
    @Test fun obsoleteTokenNeverBecomesCurrentAgain(){
        val epoch=CatalogScanEpoch()
        val first=epoch.capture()
        epoch.invalidate()
        val second=epoch.capture()
        epoch.invalidate()
        assertFalse(epoch.isCurrent(first))
        assertFalse(epoch.isCurrent(second))
        epoch.requireCurrent(epoch.capture())
    }
    @Test fun supersededWorkDoesNotEnterNextPhase(){
        val epoch=CatalogScanEpoch()
        val token=epoch.capture()
        epoch.invalidate()
        var entered=false
        try{
            epoch.requireCurrent(token)
            entered=true
            fail("Stale token accepted")
        }catch(_:CatalogScanEpoch.Superseded){}
        assertFalse(entered)
    }
    @Test fun invalidationIsVisibleToWorker(){
        val epoch=CatalogScanEpoch()
        val token=epoch.capture()
        val started=CountDownLatch(1)
        val proceed=CountDownLatch(1)
        val stale=java.util.concurrent.atomic.AtomicBoolean()
        val worker=Thread{
            started.countDown()
            proceed.await()
            try{epoch.requireCurrent(token)}
            catch(_:CatalogScanEpoch.Superseded){stale.set(true)}
        }
        worker.start()
        started.await()
        epoch.invalidate()
        proceed.countDown()
        worker.join()
        assertTrue(stale.get())
    }
}
