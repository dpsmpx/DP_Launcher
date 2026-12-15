// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class LocalSearchIndexTest {
    private val index=LocalSearchIndex()
    private val app=Entry("app:camera",Kind.APP,"Камера",Workspace.ROOT,0,0)
    private var decodes=0
    private fun search(entries:List<Entry>,query:String="камера",raw:String="",extended:Boolean=true,
                       mode:SearchMode=SearchMode.APPS):List<Entry> =
        index.search(entries,raw,extended,query,mode){
            decodes++
            if(it.isEmpty())emptyMap() else mapOf(app.id to listOf(it))
        }

    @Test fun repeatedQueriesReusePreparedIndexAndNormalizedResults(){
        val entries=listOf(app)
        val first=search(entries)
        assertEquals(entries,first)
        assertSame(first,search(entries," КАМЕРА "))
        assertEquals(1,decodes)
    }

    @Test fun equalReplacementProjectionReusesIndex(){
        val entries=listOf(app)
        val first=search(entries)
        val replacement=listOf(app.copy())
        assertNotSame(entries,replacement)
        assertSame(first,search(replacement))
        assertEquals(1,decodes)
        assertEquals(1,index.entryCount)
    }

    @Test fun renamedEntryInvalidatesCachedResult(){
        val old=search(listOf(app))
        val renamed=app.copy(label="Photo")
        assertTrue(search(listOf(renamed)).isEmpty())
        assertEquals(listOf(renamed),search(listOf(renamed),"photo"))
        assertEquals(listOf(app),old)
        assertEquals(2,decodes)
    }

    @Test fun removedEntryAndNewProjectionDoNotLeakOldMatches(){
        assertEquals(listOf(app),search(listOf(app)))
        assertTrue(search(emptyList()).isEmpty())
        assertEquals(0,index.entryCount)
        assertEquals(listOf(app),search(listOf(app)))
        assertEquals(3,decodes)
    }

    @Test fun aliasKeyChangeInvalidatesHitsAndMisses(){
        val entries=listOf(app)
        assertTrue(search(entries,"memo").isEmpty())
        assertEquals(entries,search(entries,"memo",raw="memo"))
        assertTrue(search(entries,"memo",raw="notes").isEmpty())
        assertEquals(entries,search(entries,"notes",raw="notes"))
        assertEquals(3,decodes)
    }

    @Test fun extendedFlagChangeInvalidatesTransliteration(){
        val entries=listOf(app)
        assertEquals(entries,search(entries,"kamera"))
        assertTrue(search(entries,"kamera",extended=false).isEmpty())
        assertEquals(entries,search(entries,"kamera"))
        assertEquals(3,decodes)
    }

    @Test fun clearReleasesSnapshotAndRebuildsEvenWithIdenticalKeys(){
        val entries=listOf(app)
        val before=search(entries)
        index.clear()
        index.clear()
        assertEquals(0,index.entryCount)
        val after=search(entries)
        assertEquals(before,after)
        assertNotSame(before,after)
        assertEquals(2,decodes)
    }

    @Test fun modeFiltersRemainIndependent(){
        val web=Entry("web:test",Kind.WEB,"Камера",Workspace.ROOT,1,1)
        val folder=Entry("folder:test",Kind.FOLDER,"Камера",Workspace.ROOT,2,2)
        val entries=listOf(app,web,folder)
        assertEquals(listOf(app,web),search(entries,mode=SearchMode.FULL))
        assertEquals(listOf(app),search(entries))
        assertEquals(listOf(web),search(entries,mode=SearchMode.WEB))
        assertTrue(search(entries,mode=SearchMode.CONTACTS).isEmpty())
        assertEquals(1,decodes)
    }

    @Test fun failedPreparationDoesNotPublishNewKeys(){
        val entries=listOf(app)
        val before=search(entries)
        try{
            index.search(emptyList(),"broken",true,"камера",SearchMode.APPS){error("decode failed")}
            fail("Expected decoding failure")
        }catch(expected:IllegalStateException){
            assertEquals("decode failed",expected.message)
        }
        assertEquals(1,index.entryCount)
        assertSame(before,search(entries))
        assertEquals(1,decodes)
    }
}
