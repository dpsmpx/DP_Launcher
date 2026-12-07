// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
data class LaunchStat(val count: Long, val last: Long)
enum class EmptySearch { HISTORY, RECENT, FREQUENT }
object UsageRanking {
    fun rank(entries: List<Entry>, stats: Map<String, LaunchStat>, frequent: Boolean, limit: Int): List<Entry> {
        val known=entries.filter{it.kind!=Kind.FOLDER && (stats[it.id]?.count ?: 0)>0}
        val comparator=if(frequent) compareByDescending<Entry>{stats[it.id]?.count ?: 0}
            .thenByDescending{stats[it.id]?.last ?: 0} else compareByDescending<Entry>{stats[it.id]?.last ?: 0}
            .thenByDescending{stats[it.id]?.count ?: 0}
        return known.sortedWith(comparator.thenBy{it.id}).take(limit.coerceAtLeast(0))
    }
}
