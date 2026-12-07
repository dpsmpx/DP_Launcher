// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test
class SearchEdgeTest{
    @Test fun nonTransliteratingQueryDoesNotMatchEverything(){
        val apps=listOf(Entry("app:a",Kind.APP,"Calculator",Workspace.NEW,0,0),Entry("app:b",Kind.APP,"Camera",Workspace.NEW,1,1))
        assertTrue(SearchMatcher.search("ь",apps).isEmpty())
        assertTrue(SearchMatcher.search("ъ",apps).isEmpty())
    }
}
