// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** A bounded foreground-event projection, never a partial successful scan.
 * Only personal catalog IDs can be reported; other packages still separate sessions. */
internal class UsageEventAccumulator(
    private val ids:Set<String>,private val from:Long,private val to:Long,
    private val maxEvents:Int=100_000
){
    init{require(from<=to&&maxEvents>0)}
    private var rows=0
    private var valid=true
    private var previousPackage:String?=null
    private var previousTime=Long.MIN_VALUE
    private val result=linkedMapOf<String,LaunchStat>()
    /** Call for every provider row, including non-foreground events. */
    fun accept(pkg:String?,time:Long,foreground:Boolean):Boolean{
        if(!valid||rows>=maxEvents){valid=false;return false}
        rows++
        if(!foreground)return true
        if(pkg.isNullOrBlank()||time<=0||time !in from..to||time<previousTime){
            valid=false;return false
        }
        val id=ProfileIdentity.PERSONAL+pkg
        if(id in ids){
            val old=result[id]
            val count=(old?.count ?: 0L)+if(previousPackage==pkg)0L else 1L
            result[id]=LaunchStat(count.coerceAtLeast(1L),time)
        }
        previousPackage=pkg;previousTime=time
        return true
    }
    fun complete():Map<String,LaunchStat>?=if(valid)result.toMap() else null
}
