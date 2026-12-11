// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import java.util.concurrent.atomic.AtomicLong

/** A newer invalidation makes worker-only derived data expendable.
 * The main-thread publication guard still remains authoritative. */
internal class CatalogScanEpoch{
    private val current=AtomicLong()
    fun capture():Long=current.get()
    fun invalidate(){current.incrementAndGet()}
    fun isCurrent(epoch:Long):Boolean=current.get()==epoch
    fun requireCurrent(epoch:Long){
        if(!isCurrent(epoch))throw Superseded()
    }
    class Superseded:RuntimeException()
}
