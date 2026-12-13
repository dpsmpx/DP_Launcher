// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
data class LaunchStat(val count: Long, val last: Long)
enum class EmptySearch { HISTORY, RECENT, FREQUENT }
object UsageRanking {
    fun rank(entries: List<Entry>, stats: Map<String, LaunchStat>, frequent: Boolean, limit: Int): List<Entry> =
        rank(entries.asSequence(),stats,frequent,limit)
    fun rank(entries: Sequence<Entry>, stats: Map<String, LaunchStat>, frequent: Boolean, limit: Int): List<Entry> {
        data class Ranked(val entry:Entry,val stat:LaunchStat,val position:Int)
        val comparator=if(frequent) compareByDescending<Ranked>{it.stat.count}
            .thenByDescending{it.stat.last} else compareByDescending<Ranked>{it.stat.last}
            .thenByDescending{it.stat.count}
        val known=entries.mapIndexedNotNull{index,e->
            val stat=stats[e.id]
            if(e.kind!=Kind.FOLDER&&stat!=null&&stat.count>0&&stat.last>0)Ranked(e,stat,index) else null
        }
        return BoundedSearchRanking.first(known,limit,comparator.thenBy{it.entry.id}.thenBy{it.position}).map{it.entry}
    }
}
