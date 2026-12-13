// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

object UnusedPolicy {
    const val DAY_MS=86_400_000L
    /** Evidence is local observation, not proof the app was never used. */
    fun candidates(entries:List<Entry>,observed:Map<String,Long>,stats:Map<String,LaunchStat>,now:Long,days:Int):List<Entry>{
        if(now<=0)return emptyList()
        val cutoff=now-days.coerceIn(1,365)*DAY_MS
        return entries.filter{e->
            val first=observed[e.id] ?: return@filter false
            val stat=stats[e.id]
            e.kind==Kind.APP && first>0 && first<=cutoff &&
                (stat==null||stat.count>0&&stat.last>0&&stat.last<=cutoff)
        }.sortedWith(compareBy<Entry>({maxOf(observed[it.id] ?: now,stats[it.id]?.last ?: 0)},{it.label},{it.id}))
    }
    /** An open confirmation is not permission to move a changed/stale entry.
     * All selected entries must still be eligible; never partially archive. */
    fun confirmed(shown:List<Entry>,selected:BooleanArray,current:List<Entry>):List<String>?{
        if(shown.size!=selected.size)return null
        val chosen=shown.filterIndexed{i,_->selected[i]}
        if(chosen.isEmpty()||chosen.map{it.id}.distinct().size!=chosen.size)return null
        val live=current.associateBy{it.id}
        if(chosen.any{live[it.id]!=it})return null
        return chosen.map{it.id}
    }
}
