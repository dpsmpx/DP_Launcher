// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class PreparedSearchTest{
    private fun entry(id:String,label:String)=Entry("app:"+id,Kind.APP,label,Workspace.ROOT,0,0)
    @Test fun exactLabelAliasPrefixAndPackageKeepPriority(){
        val apps=listOf(entry("org.camera","Other"),entry("b","Camera Pro"),entry("c","Photo"),entry("d","Camera"))
        val index=SearchMatcher.prepare(apps,mapOf("app:c" to listOf("Camera")))
        assertEquals(listOf("app:d","app:c","app:b","app:org.camera"),index.search("camera").map{it.id})
        assertEquals(listOf("app:d","app:c","app:b","app:org.camera"),index.search("camera").map{it.id})
    }
    @Test fun reusableIndexHandlesTransliterationAndKeyboard(){
        val apps=listOf(entry("cam","Камера"),entry("other","Notes"))
        val index=SearchMatcher.prepare(apps)
        assertEquals("app:cam",index.search("kamera").first().id)
        assertEquals("app:cam",index.search("rfvthf").first().id)
        assertTrue(index.search("").isEmpty())
        assertTrue(SearchMatcher.prepare(apps,extended=false).search("kamera").isEmpty())
    }
    @Test fun deterministicModesCacheNormalizedQueriesAndSeparateModes(){
        val apps=listOf(entry("cam","Camera"),Entry("folder:camera",Kind.FOLDER,"Camera",Workspace.ROOT,0,0))
        val index=SearchMatcher.prepare(apps)
        val all=index.searchMode("camera",SearchMode.FULL)
        assertSame(all,index.searchMode(" CAMERA ",SearchMode.FULL))
        assertEquals(1,index.cachedQueries())
        assertEquals(listOf(apps.first()),index.searchMode("camera",SearchMode.APPS))
        assertEquals(listOf(apps.first()),all)
        assertTrue(index.searchMode("camera",SearchMode.SHORTCUTS).isEmpty())
        assertEquals(listOf(apps.first()),index.search("camera"))
        assertEquals(3,index.cachedQueries())
        assertTrue(index.searchMode("camera",SearchMode.CONTACTS).isEmpty())
        assertTrue(index.searchMode("  ",SearchMode.FULL).isEmpty())
        assertEquals(3,index.cachedQueries())
    }
    @Test fun arbitraryPredicatesAreNotCachedAndSnapshotChangesAreIndependent(){
        val apps=listOf(entry("cam","Camera"))
        val index=SearchMatcher.prepare(apps)
        assertTrue(index.search("camera"){false}.isEmpty())
        assertEquals(apps,index.search("camera"){true})
        assertEquals(0,index.cachedQueries())
        assertEquals(apps,index.searchMode("camera",SearchMode.APPS))
        val changed=SearchMatcher.prepare(listOf(entry("cam","Photo")))
        assertTrue(changed.searchMode("camera",SearchMode.APPS).isEmpty())
        assertEquals(apps,index.searchMode("camera",SearchMode.APPS))
        val aliases=SearchMatcher.prepare(apps,mapOf("app:cam" to listOf(" Memo ","MEMO","memo")))
        assertEquals(apps,aliases.searchMode("memo",SearchMode.APPS))
        assertTrue(index.searchMode("memo",SearchMode.APPS).isEmpty())
    }
    @Test fun queryCacheIsLruAndCachesMisses(){
        val cache=SearchQueryCache(maxQueries=2,maxReferences=10)
        var calls=0
        fun query(q:String)=cache.getOrCompute(q,SearchMode.FULL){calls++;emptyList()}
        query("a");query("b");query("a");query("c")
        assertEquals(3,calls)
        assertEquals(2,cache.size())
        query("a");assertEquals(3,calls)
        query("b");assertEquals(4,calls)
    }
    @Test fun queryCacheBoundsReferencesAndSkipsOversizedKeysAndResults(){
        val cache=SearchQueryCache(maxQueries=8,maxReferences=3,maxQueryLength=4)
        val apps=(1..4).map{entry("$it","App $it")}
        var calls=0
        fun query(q:String,n:Int)=cache.getOrCompute(q,SearchMode.APPS){calls++;apps.take(n)}
        query("a",2);query("b",2)
        assertEquals(1,cache.size());assertEquals(2,cache.referenceCount())
        query("b",2);assertEquals(2,calls)
        query("a",2);assertEquals(3,calls)
        repeat(2){assertEquals(apps,query("big",4));query("longer",1)}
        assertEquals(7,calls)
        assertEquals(1,cache.size());assertEquals(2,cache.referenceCount())
    }
    @Test fun queryCacheFreezesCallerList(){
        val cache=SearchQueryCache()
        val mutable=mutableListOf(entry("cam","Camera"))
        val first=cache.getOrCompute("cam",SearchMode.APPS){mutable}
        mutable.clear()
        assertEquals(1,first.size)
        assertSame(first,cache.getOrCompute("cam",SearchMode.APPS){error("cache missed")})
        assertEquals(1,cache.referenceCount())
    }
    @Test fun newAliasSnapshotDoesNotMutateOldIndex(){
        val apps=listOf(entry("one","Notes"))
        val old=SearchMatcher.prepare(apps)
        val next=SearchMatcher.prepare(apps,mapOf("app:one" to listOf("memo")))
        assertTrue(old.search("memo").isEmpty())
        assertEquals("app:one",next.search("memo").single().id)
    }
}
