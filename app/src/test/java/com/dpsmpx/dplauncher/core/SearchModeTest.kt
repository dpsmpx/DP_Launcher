// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class SearchModeTest{
    @Test fun contactActionRequiresEveryLiveCondition(){
        for(active in listOf(false,true))for(permitted in listOf(false,true))for(visible in listOf(false,true))
            assertEquals(active&&permitted&&visible,SearchSubmission.activeContactAction(active,permitted,visible))
    }
    @Test fun shortContactQueryDoesNotImplicitlyFallThroughToWeb(){
        for(q in listOf(""," ","a"," я ")){
            assertFalse(SearchSubmission.contactQueryReady(q))
            for(order in SearchOrder.entries){
                assertEquals(if(order.contactsBeforeWeb())SearchTarget.NONE else SearchTarget.WEB,
                    SearchSubmission.target(false,false,true,false,true,order))
                assertEquals(SearchTarget.LOCAL,SearchSubmission.target(true,false,false,false,true,order))
            }
        }
        for(q in listOf("Ив","12"," ab "))assertTrue(SearchSubmission.contactQueryReady(q))
    }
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
        assertTrue(ws.restore(ws.snapshot()+folder,true))
        assertFalse(ws.searchEntries().any{it.kind==Kind.FOLDER})
        val inside=Entry("app:inside",Kind.APP,"Tools",folder.id,0,0)
        val archived=Entry("app:archived",Kind.APP,"Tools",Workspace.ARCHIVE,0,0)
        assertTrue(ws.restore(ws.snapshot()+listOf(inside,archived),true))
        assertEquals(listOf(inside),ws.searchEntries())
        ws.includeHidden=true
        assertEquals(setOf(inside,archived),ws.searchEntries().toSet())
        assertTrue(ws.search("Tools").none{it.kind==Kind.FOLDER})
        assertEquals(setOf(inside.id,archived.id),ws.search("Tools").map{it.id}.toSet())
        ws.includeHidden=false
        assertEquals(listOf(inside),ws.searchEntries())
        assertEquals(listOf(inside),ws.search("Tools"))
    }
    @Test fun migratedArchiveRemainsHiddenAcrossEverySearchMode(){
        val ws=Workspace()
        val folder=Entry("folder:legacy",Kind.FOLDER,"Tools",Workspace.ARCHIVE,0,0)
        val app=Entry("app:hidden",Kind.APP,"Tools",folder.id,0,0)
        val url=requireNotNull(WebLink.normalize("example.com"))
        val web=Entry(WebLink.id(url),Kind.WEB,"Tools",folder.id,1,1,payload=url)
        val profile=Entry("profile:fixture:10:com.example.tools",Kind.APP,"Tools",folder.id,2,2)
        val legacy=ws.snapshot()+listOf(folder,app,web,profile)
        assertFalse(ws.restore(legacy,true))
        assertTrue(ws.restoreLegacy(legacy,true))
        assertEquals(Workspace.ROOT,ws.get(folder.id)?.parent)
        for(e in listOf(app,web,profile))assertTrue(ws.isArchived(e.id))
        for(mode in SearchMode.entries)assertTrue(SearchMatcher.prepare(ws.searchEntries()).searchMode("Tools",mode).isEmpty())
        ws.includeHidden=true
        val prepared=SearchMatcher.prepare(ws.searchEntries())
        assertEquals(setOf(app.id,web.id),prepared.searchMode("Tools",SearchMode.FULL).map{it.id}.toSet())
        assertEquals(listOf(app.id),prepared.searchMode("Tools",SearchMode.APPS).map{it.id})
        assertEquals(listOf(web.id),prepared.searchMode("Tools",SearchMode.WEB).map{it.id})
        assertEquals(listOf(web.id),prepared.searchMode("Tools",SearchMode.SHORTCUTS).map{it.id})
        assertTrue(prepared.searchMode("Tools",SearchMode.CONTACTS).isEmpty())
        ws.visibleProfileApps=setOf(profile.id)
        assertEquals(setOf(app.id,profile.id),SearchMatcher.prepare(ws.searchEntries()).searchMode("Tools",SearchMode.APPS).map{it.id}.toSet())
        ws.includeHidden=false
        assertTrue(ws.searchEntries().isEmpty())
    }
}
