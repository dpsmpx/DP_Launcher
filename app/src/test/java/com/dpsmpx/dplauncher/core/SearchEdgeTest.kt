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
    @Test fun literalSingleCharacterAndMultiCharacterLayout(){
        val apps=listOf(Entry("app:a",Kind.APP,"Camera",Workspace.NEW,0,0),Entry("app:b",Kind.APP,"Соль",Workspace.NEW,1,1))
        assertEquals(listOf("app:b"),SearchMatcher.search("ь",apps).map{it.id})
        assertEquals(listOf("app:a"),SearchMatcher.search("сфьукф",apps).map{it.id})
        assertTrue(SearchMatcher.search("сфьукф",apps,extended=false).isEmpty())
    }
    @Test fun packageMatchesAfterLabels(){
        val entries=listOf(Entry("app:com.example.camera",Kind.APP,"Photos",Workspace.NEW,0,0),Entry("app:com.other",Kind.APP,"Camera",Workspace.NEW,1,1))
        assertEquals(listOf("app:com.other","app:com.example.camera"),SearchMatcher.search("camera",entries).map{it.id})
        assertEquals(listOf("app:com.example.camera"),SearchMatcher.search("com.example.camera",entries).map{it.id})
    }
}
