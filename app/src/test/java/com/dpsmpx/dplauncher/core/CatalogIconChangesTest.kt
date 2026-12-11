// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class CatalogIconChangesTest{
    @Test fun scopedChangesKeepOtherProfilesAndPacksSeparate(){
        val own="app:com.pack"
        val work="profile:fixture:10:com.pack"
        val secondary=CatalogIconChanges.forIds(listOf(work))
        assertFalse(secondary.affectsPersonal())
        assertFalse(secondary.requiresPackReload("com.pack",listOf("com.pack")))
        assertEquals(setOf(work),secondary.ids)
        val personal=CatalogIconChanges.forIds(listOf(own))
        assertTrue(personal.affectsPersonal())
        assertTrue(personal.requiresPackReload("com.pack",emptyList()))
        assertTrue(personal.requiresPackReload("",listOf("com.pack")))
        assertFalse(personal.requiresPackReload("com.other",listOf("com.other")))
    }
    @Test fun discardedScanAndNewEventsAreMergedWithoutLosingIds(){
        val captured=CatalogIconChanges.forIds(listOf("app:a","app:b"))
        val newer=CatalogIconChanges.forIds(listOf("app:b","app:c"))
        val merged=newer.merge(captured)
        assertEquals(setOf("app:a","app:b","app:c"),merged.ids)
        assertEquals(setOf("app:a","app:b"),captured.ids)
        assertSame(merged,merged.merge(CatalogIconChanges.NONE))
        assertSame(merged,CatalogIconChanges.NONE.merge(merged))
        assertFalse(merged.full)
        assertTrue(runCatching{(merged.ids as MutableSet<String>).clear()}.isFailure)
    }
    @Test fun burstLimitsDistinctIdsAndPreservesFullReset(){
        val exact=CatalogIconChanges.forIds((0 until CatalogIconChanges.MAX_IDS).map{"app:$it"})
        assertFalse(exact.full)
        assertEquals(CatalogIconChanges.MAX_IDS,exact.ids.size)
        assertFalse(exact.merge(exact).full)
        val full=exact.merge(CatalogIconChanges.forIds(listOf("app:extra")))
        assertSame(CatalogIconChanges.FULL,full)
        assertTrue(full.ids.isEmpty())
        assertTrue(full.affectsPersonal())
        assertTrue(full.requiresPackReload("",emptyList()))
        assertSame(full,full.merge(exact))
        assertSame(full,exact.merge(full))
        assertEquals(setOf("app:a"),CatalogIconChanges.forIds(List(1000){"app:a"}).ids)
    }
    @Test fun iconOnlyChangesSelectSearchRowsWithoutChangingLogicalIdentity(){
        val personal=CatalogIconChanges.forIds(listOf("app:a"))
        val secondary=CatalogIconChanges.forIds(listOf("profile:fixture:10:a"))
        assertTrue(personal.affectsRow(Kind.APP,"app:a"))
        assertFalse(personal.affectsRow(Kind.APP,"app:b"))
        assertFalse(personal.affectsRow(Kind.APP,"profile:fixture:10:a"))
        assertTrue(secondary.affectsRow(Kind.APP,"profile:fixture:10:a"))
        assertFalse(secondary.affectsRow(Kind.APP,"app:a"))
        assertTrue(personal.affectsRow(Kind.PINNED,"pin:fixture"))
        assertFalse(secondary.affectsRow(Kind.PINNED,"pin:fixture"))
        assertFalse(personal.affectsRow(Kind.WEB,"app:a"))
        assertFalse(CatalogIconChanges.FULL.affectsRow(Kind.WEB,"web:fixture"))
        assertFalse(CatalogIconChanges.FULL.affectsRow(Kind.FOLDER,"folder:fixture"))
        assertTrue(CatalogIconChanges.FULL.affectsRow(Kind.APP,"app:b"))
        assertTrue(CatalogIconChanges.FULL.affectsRow(Kind.PINNED,"pin:fixture"))
        assertFalse(CatalogIconChanges.NONE.affectsRow(Kind.APP,"app:a"))
        assertFalse(CatalogIconChanges.NONE.affectsRow(Kind.PINNED,"pin:fixture"))
        assertTrue(personal.merge(secondary).affectsRow(Kind.APP,"profile:fixture:10:a"))
    }
    @Test fun inputMutationCannotChangeCapturedEvents(){
        val source=mutableListOf("app:old")
        val snapshot=CatalogIconChanges.forIds(source)
        source[0]="app:new"
        assertEquals(setOf("app:old"),snapshot.ids)
        assertSame(CatalogIconChanges.NONE,CatalogIconChanges.forIds(emptyList()))
        assertFalse(CatalogIconChanges.NONE.requiresPackReload("com.pack",listOf("com.pack")))
    }
}
