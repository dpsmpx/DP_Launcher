// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** One profile, one scan. Publish only after the caller rechecks profile state. */
internal class CatalogActivityGroups<T : Any>(activityCount: Int) {
    // Limit the initial reservation when many activities belong to a single package.
    private val groups = LinkedHashMap<String, List<T>>(activityCount.coerceIn(0, 2048) * 4 / 3 + 1)
    private var multiple: ArrayList<ArrayList<T>>? = null
    private var finished = false
    val aliasPackages: Int get() = multiple?.size ?: 0

    fun add(id: String, activity: T) {
        check(!finished)
        when (val previous = groups[id]) {
            null -> groups[id] = listOf(activity)
            is ArrayList<T> -> previous.add(activity)
            else -> {
                val aliases = ArrayList<T>(2)
                aliases.add(previous.single())
                aliases.add(activity)
                groups[id] = aliases
                (multiple ?: ArrayList<ArrayList<T>>().also { multiple = it }).add(aliases)
            }
        }
    }

    /** Singletons need neither a backing array nor a visit during sorting. */
    fun finish(className: (T) -> String): LinkedHashMap<String, List<T>> {
        check(!finished)
        finished = true
        multiple?.forEach { it.sortBy(className) }
        return groups
    }
}
