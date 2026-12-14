// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class SearchDialogDraftTest{
    @Test fun aliasesTrimDropEmptyAndKeepCaseSensitiveFirstOccurrence(){
        assertEquals(listOf("Alpha","alpha","Бета"),SearchAliasInput.parse(" Alpha, alpha, ,Бета,Alpha,  "))
        assertTrue(SearchAliasInput.parse(" , \t ,").isEmpty())
    }
    @Test fun aliasLimitAppliesAfterDeduplication(){
        val raw=(listOf("a","a")+(1..30).map{"alias$it"}).joinToString(",")
        val expected=listOf("a")+(1..19).map{"alias$it"}
        assertEquals(expected,SearchAliasInput.parse(raw))
    }
    @Test fun hiddenCategoriesPreserveStoredPrefixesAndOrder(){
        assertEquals(listOf("","app:","contact:","history:","web:"),HiddenResultCategory.values().map{it.prefix})
    }
    @Test fun selectionSurvivesFilteringAndRemovesOnlyExplicitUncheckedKey(){
        val state=HiddenResultSelection()
        state.set("app:a",true);state.set("history:b",true);state.set("app:a",true)
        assertEquals(2,state.size)
        assertTrue(state.contains("app:a"));assertFalse(state.contains("app:other"))
        state.set("app:a",false)
        assertEquals(setOf("history:b"),state.snapshot())
    }
    @Test fun selectionSnapshotIsIndependentAndEmptySelectionIsSafe(){
        val state=HiddenResultSelection()
        assertTrue(state.snapshot().isEmpty())
        state.set("web:a",true);val snapshot=state.snapshot()
        state.set("web:a",false);state.set("contact:b",true)
        assertEquals(setOf("web:a"),snapshot)
        assertEquals(setOf("contact:b"),state.snapshot())
    }
}
