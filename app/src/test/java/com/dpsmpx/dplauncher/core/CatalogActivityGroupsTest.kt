// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class CatalogActivityGroupsTest {
    private data class Activity(val name: String, val sequence: Int = 0)

    @Test fun noActivitiesOrOnlySingletonsNeverReadClassNames() {
        for (size in listOf(0, 1, 50, 200, 500, 2000)) {
            val groups = CatalogActivityGroups<Activity>(size)
            repeat(size) { groups.add("app:$it", Activity("name$it")) }
            val result = groups.finish { error("singleton compared") }
            assertEquals(size, result.size)
            assertEquals(0, groups.aliasPackages)
            assertEquals((0 until size).map { "app:$it" }, result.keys.toList())
            result.values.forEachIndexed { index, items ->
                assertEquals(Activity("name$index"), items.single())
            }
        }
    }

    @Test fun interleavedAliasesKeepFirstPackageOrderAndStableClassOrder() {
        val groups = CatalogActivityGroups<Activity>(7)
        val rows = listOf(
            "b" to Activity("Z"), "a" to Activity("B"), "c" to Activity("Single"),
            "b" to Activity("A", 2), "a" to Activity("A"),
            "b" to Activity("A", 1), "b" to Activity("C")
        )
        for ((key, value) in rows) groups.add(key, value)
        val result = groups.finish { check(it.name != "Single"); it.name }
        assertEquals(listOf("b", "a", "c"), result.keys.toList())
        assertEquals(2, groups.aliasPackages)
        assertEquals(rows.groupBy({ it.first }, { it.second })
            .mapValues { it.value.sortedBy(Activity::name) }, result)
        assertSame(rows[3].second, result.getValue("b").first())
    }

    @Test fun scopeAndScanIsolationSurviveChangesToPrimaryAlias() {
        val work = ProfileIdentity.scope("00000000-0000-0000-0000-000000000001", 7) + "editor"
        val personal = ProfileIdentity.PERSONAL + "editor"
        val initial = CatalogActivityGroups<Activity>(3).apply {
            add(personal, Activity("Z"))
            add(work, Activity("B"))
            add(personal, Activity("A"))
        }.finish(Activity::name)
        val refreshed = CatalogActivityGroups<Activity>(1).apply {
            add(personal, Activity("Z"))
        }.finish(Activity::name)
        assertEquals("Z", refreshed.getValue(personal).single().name)
        assertFalse(work in refreshed)
        assertEquals("A", initial.getValue(personal).first().name)
        assertEquals("B", initial.getValue(work).single().name)
    }

    @Test fun closedBuilderCannotChangePublishedSnapshot() {
        val groups = CatalogActivityGroups<Activity>(1)
        groups.add("id", Activity("A"))
        val snapshot = groups.finish(Activity::name)
        assertThrows(IllegalStateException::class.java) { groups.add("id", Activity("B")) }
        assertThrows(IllegalStateException::class.java) { groups.finish(Activity::name) }
        assertEquals(listOf(Activity("A")), snapshot["id"])
    }

    @Test fun reservationBoundNeverLimitsResultsOrAliases() {
        val groups = CatalogActivityGroups<Activity>(Int.MAX_VALUE)
        repeat(4096) { groups.add("app:$it", Activity("X")) }
        repeat(300) { groups.add("app:0", Activity(it.toString())) }
        val result = groups.finish(Activity::name)
        assertEquals(4096, result.size)
        assertEquals(301, result.getValue("app:0").size)
        assertEquals("0", result.getValue("app:0").first().name)
    }
}
