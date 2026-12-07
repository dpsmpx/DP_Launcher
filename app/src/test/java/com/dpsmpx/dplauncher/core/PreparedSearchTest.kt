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
    @Test fun newAliasSnapshotDoesNotMutateOldIndex(){
        val apps=listOf(entry("one","Notes"))
        val old=SearchMatcher.prepare(apps)
        val next=SearchMatcher.prepare(apps,mapOf("app:one" to listOf("memo")))
        assertTrue(old.search("memo").isEmpty())
        assertEquals("app:one",next.search("memo").single().id)
    }
}
