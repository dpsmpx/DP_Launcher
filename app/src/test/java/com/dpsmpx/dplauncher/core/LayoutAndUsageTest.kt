// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test
class LayoutAndUsageTest {
    private val p=Orientation.PORTRAIT
    @Test fun capacityAndCancellation(){
        val w=Workspace();assertTrue(w.reconcile(listOf(CatalogItem("app:a","A",null))))
        assertTrue(w.fitsRoot(p,1))
        val before=w.snapshot()
        assertFalse(w.moveInto("app:a",Workspace.ROOT,p,1))
        assertFalse(w.createFolder("folder:x","X",Workspace.ROOT,p,1))
        assertEquals(before,w.snapshot())
    }
    @Test fun folderStyleAndLock(){
        val w=Workspace();assertTrue(w.reconcile(listOf(CatalogItem("app:a","A",null))))
        assertTrue(w.styleFolder(Workspace.NEW,123,"app:a"))
        assertEquals("app:a",w.get(Workspace.NEW)?.folderIcon)
        assertFalse(w.styleFolder(Workspace.NEW,456,"missing"))
        w.locked=true;assertFalse(w.styleFolder(Workspace.NEW,456,null))
        assertEquals(123,w.get(Workspace.NEW)?.folderColor)
    }
    @Test fun invalidTimestampIsNotRanked(){
        val app=Entry("a",Kind.APP,"A",Workspace.ROOT,0,0)
        assertTrue(UsageRanking.rank(listOf(app),mapOf("a" to LaunchStat(1,0)),false,10).isEmpty())
    }
    @Test fun ranking(){
        val apps=listOf(Entry("a",Kind.APP,"A",Workspace.ROOT,0,0),Entry("b",Kind.APP,"B",Workspace.ROOT,1,1),Entry("c",Kind.APP,"C",Workspace.ROOT,2,2))
        val s=mapOf("a" to LaunchStat(10,100),"b" to LaunchStat(2,200))
        assertEquals(listOf("b","a"),UsageRanking.rank(apps,s,false,10).map{it.id})
        assertEquals(listOf("a"),UsageRanking.rank(apps,s,true,1).map{it.id})
    }
}
