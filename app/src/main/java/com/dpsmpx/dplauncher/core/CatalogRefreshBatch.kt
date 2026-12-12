// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** Main-thread scheduling policy, independent of Android. A quiet window
 * coalesces bursts, while a hard deadline prevents indefinite postponement.
 * Only noncritical personal package additions/changes use this policy. */
internal class CatalogRefreshBatch(
    private val quietMs:Long=240,
    private val maxMs:Long=500
){
    init{require(quietMs>0&&maxMs>=quietMs)}
    private var firstAt:Long?=null
    var hasDeferredRefresh=false
        private set
    // A direct refresh or an expired batch already waiting for the worker
    // must not lose priority when another noncritical event opens a window.
    fun deferRefresh(){hasDeferredRefresh=true}
    fun consumeDeferredRefresh():Boolean{
        val deferred=hasDeferredRefresh
        hasDeferredRefresh=false
        return deferred
    }
    fun restartAfterStale():Boolean=consumeDeferredRefresh()||deadline==null
    var deadline:Long?=null
        private set
    fun offer(now:Long):Long{
        require(now>=0)
        val first=firstAt?:now.also{firstAt=it}
        require(now>=first)
        val due=minOf(now+quietMs,first+maxMs)
        deadline=due
        return due
    }
    fun clear(){
        firstAt=null
        deadline=null
    }
    fun consumeIfDue(now:Long):Boolean{
        val due=deadline?:return false
        if(now<due)return false
        clear()
        return true
    }
}
