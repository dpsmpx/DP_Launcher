// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** A window-metrics estimate is only a fallback until the padded root is laid out.
 * Never reuse measurements for a different estimated window/edge configuration.
 * Activity-local, main-thread only; no persisted layout changes. */
internal class WorkspaceViewport{
    private var estimate:Pair<Int,Int>?=null
    private var measured:Pair<Int,Int>?=null
    fun resolve(fallback:Pair<Int,Int>):Pair<Int,Int> =
        if(estimate==fallback)measured ?: fallback else fallback
    fun observe(fallback:Pair<Int,Int>,actual:Pair<Int,Int>){
        if(actual.first<=0||actual.second<=0)return
        estimate=fallback;measured=actual
    }
}
