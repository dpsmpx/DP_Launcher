// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class SearchModeTest{
    @Test fun prefixesAndSourceFilters(){
        assertEquals(listOf("full/","apps/","contacts/","web/","shortcuts/"),SearchMode.entries.map{it.prefix})
        for(mode in SearchMode.entries){
            assertEquals(mode,SearchMode.fromStored(mode.name))
            assertEquals(mode,SearchMode.fromStored(mode.prefix))
        }
        assertEquals(SearchMode.FULL,SearchMode.fromStored("unknown"))
        assertEquals(setOf(Kind.APP),Kind.entries.filter{SearchMode.APPS.allows(it)}.toSet())
        assertEquals(setOf(Kind.WEB),Kind.entries.filter{SearchMode.WEB.allows(it)}.toSet())
        assertEquals(setOf(Kind.WEB,Kind.PINNED),Kind.entries.filter{SearchMode.SHORTCUTS.allows(it)}.toSet())
        assertEquals(SearchMode.FULL,SearchMode.fromStored("FOLDERS"))
        assertEquals(SearchMode.FULL,SearchMode.fromStored("folders/"))
        assertNull(SearchMode.typedPrefix("folders/ Tools"))
        assertTrue(SearchMode.entries.none{it.allows(Kind.FOLDER)})
        assertFalse(SearchMode.CONTACTS.allows(Kind.APP))
        assertTrue(SearchMode.CONTACTS.contacts(false))
        assertFalse(SearchMode.FULL.contacts(false))
        assertTrue(SearchMode.WEB.web(false))
        assertFalse(SearchMode.FULL.web(false))
    }
    @Test fun enterUsesFirstResultWithoutRacingContacts(){
        assertEquals(SearchTarget.LOCAL,SearchSubmission.target(true,true,true,true))
        assertEquals(SearchTarget.WAIT,SearchSubmission.target(false,false,true,true))
        assertEquals(SearchTarget.CONTACT,SearchSubmission.target(false,true,true,false))
        assertEquals(SearchTarget.WEB,SearchSubmission.target(false,false,true,false))
        assertEquals(SearchTarget.NONE,SearchSubmission.target(false,false,true,false,true))
        assertEquals(SearchTarget.NONE,SearchSubmission.target(false,false,false,false))
    }
    @Test fun typedCommandsOnlyConsumeKnownLeadingPrefix(){
        for(mode in SearchMode.entries){
            assertEquals(mode,SearchMode.typedPrefix(mode.prefix))
            assertEquals(mode,SearchMode.typedPrefix(mode.prefix.uppercase()+"query"))
        }
        for(text in listOf("https://example.test/apps/","app/","some apps/","/apps/","web","folder/name","")){
            assertNull(text,SearchMode.typedPrefix(text))
        }
    }
    @Test fun commandSeparatorWhitespaceIsConsumedButQueryTextRemains(){
        val text="SHORTCUTS/  Tools / Work"
        val mode=requireNotNull(SearchMode.typedPrefix(text))
        assertEquals("Tools / Work",text.substring(SearchMode.prefixLength(text,mode)))
        assertEquals(5,SearchMode.prefixLength("apps/",SearchMode.APPS))
        assertEquals(7,SearchMode.prefixLength("apps/  ",SearchMode.APPS))
    }
    @Test fun customSourceOrderControlsEnterAndAsyncWait(){
        assertEquals(SearchOrder.LOCAL_CONTACT_WEB,SearchOrder.fromStored("invalid"))
        for(order in SearchOrder.entries){
            assertEquals(order,SearchOrder.fromStored(order.name))
            assertEquals(3,order.sources.toSet().size)
            assertEquals(order.sources.first(),SearchSubmission.target(true,true,true,false,order=order))
            assertEquals(if(order.sources.first()==SearchTarget.CONTACT)SearchTarget.WAIT else order.sources.first(),
                SearchSubmission.target(true,false,true,true,order=order))
        }
        assertEquals(SearchTarget.WEB,SearchSubmission.target(false,false,true,true,order=SearchOrder.WEB_CONTACT_LOCAL))
        assertEquals(SearchTarget.WEB,SearchSubmission.target(false,false,true,false,true,SearchOrder.WEB_CONTACT_LOCAL))
        assertEquals(SearchTarget.NONE,SearchSubmission.target(false,false,true,false,true,SearchOrder.CONTACT_WEB_LOCAL))
        assertEquals(SearchTarget.LOCAL,SearchSubmission.target(true,false,true,false,true,SearchOrder.CONTACT_WEB_LOCAL))
        assertEquals(SearchTarget.CONTACT,SearchSubmission.target(false,true,false,false,order=SearchOrder.WEB_LOCAL_CONTACT))
    }
    @Test fun foldersNeverAppearAndArchiveVisibilityIsPreserved(){
        val ws=Workspace()
        val folder=Entry("folder:fixture",Kind.FOLDER,"Tools",Workspace.ROOT,1,1)
        val hidden=Entry("folder:hidden",Kind.FOLDER,"Hidden",Workspace.ARCHIVE,0,0)
        assertTrue(ws.restore(ws.snapshot()+listOf(folder,hidden),true))
        assertFalse(ws.searchEntries().any{it.kind==Kind.FOLDER})
        val inside=Entry("app:inside",Kind.APP,"Tools",folder.id,0,0)
        val archived=Entry("app:archived",Kind.APP,"Tools",hidden.id,0,0)
        assertTrue(ws.restore(ws.snapshot()+listOf(inside,archived),true))
        assertEquals(listOf(inside),ws.searchEntries())
        ws.includeHidden=true
        assertEquals(setOf(inside,archived),ws.searchEntries().toSet())
        assertTrue(ws.search("Tools").none{it.kind==Kind.FOLDER})
    }
}
