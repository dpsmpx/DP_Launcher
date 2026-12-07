// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

object UnusedPolicy {
    const val DAY_MS=86_400_000L
    /** Evidence is local observation, not proof the app was never used. */
    fun candidates(entries:List<Entry>,observed:Map<String,Long>,stats:Map<String,LaunchStat>,now:Long,days:Int):List<Entry>{
        val cutoff=now-days.coerceIn(1,365)*DAY_MS
        return entries.filter{e->
            val first=observed[e.id] ?: return@filter false
            e.kind==Kind.APP && first>0 && maxOf(first,stats[e.id]?.last ?: 0)<=cutoff
        }.sortedWith(compareBy<Entry>({maxOf(observed[it.id] ?: now,stats[it.id]?.last ?: 0)},{it.label},{it.id}))
    }
}
