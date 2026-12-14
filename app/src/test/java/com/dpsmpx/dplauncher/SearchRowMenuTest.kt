// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import com.dpsmpx.dplauncher.core.*
import org.junit.Assert.*
import org.junit.Test

class SearchRowMenuTest{
    private fun menu(row:SearchRow)=SearchRowMenu.create(row,{it.label},{id->"res:$id"})
    private val hide=SearchRowAction.HIDE
    private fun entry(kind:Kind)=Entry("test:id",kind,"Label",Workspace.ROOT,0,0)
    @Test fun appActionsAndFolderExclusion(){
        for(kind in listOf(Kind.APP,Kind.WEB,Kind.PINNED)){
            assertEquals(SearchRowMenu("Label",listOf(hide,SearchRowAction.ALIASES)),menu(SearchRow.App(entry(kind))))
        }
        assertNull(menu(SearchRow.App(entry(Kind.FOLDER))))
    }
    @Test fun contactAndHistoryDoNotExposeOtherActions(){
        assertEquals(SearchRowMenu("Demo",listOf(hide,SearchRowAction.COPY_NUMBER)),menu(SearchRow.Contact(PhoneHit("Demo","1234"))))
        assertEquals(SearchRowMenu("Query",listOf(hide)),menu(SearchRow.History("Query")))
    }
    @Test fun directAndSearchWebTitlesRemainDistinct(){
        val url="https://example.test"
        assertEquals(SearchRowMenu("res:${R.string.search_hidden_url}: $url",listOf(hide)),menu(SearchRow.Web(url,true)))
        assertEquals(SearchRowMenu("res:${R.string.search_hidden_web}: $url",listOf(hide)),menu(SearchRow.Web(url,false)))
    }
    @Test fun embeddedResultPreservesActionOrder(){
        val row=SearchRow.EmbeddedResult(EmbeddedWebHit("Title","https://example.test","Snippet"))
        assertEquals(SearchRowMenu("Title: https://example.test",listOf(hide,SearchRowAction.COPY_URL,SearchRowAction.SAVE_URL)),menu(row))
    }
    @Test fun statusAndControlRowsHaveNoMenu(){
        for(row in listOf(SearchRow.ContactLoading,SearchRow.ContactPermission,SearchRow.ContactRetry,
            SearchRow.EmbeddedSetup,SearchRow.EmbeddedMore(false,2),SearchRow.EmbeddedCancel,
            SearchRow.ContactMore(60),SearchRow.EmbeddedPageEnd)){
            assertNull(menu(row))
        }
    }
}
