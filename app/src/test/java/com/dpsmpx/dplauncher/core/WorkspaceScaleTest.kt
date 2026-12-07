// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test
class WorkspaceScaleTest{
    @Test fun catalog2000(){
        val w=Workspace()
        val apps=(0 until 2000).map{CatalogItem("app:"+it,"App "+it,null)}
        assertTrue(w.reconcile(apps))
        val before=w.snapshot()
        assertTrue(w.reconcile(apps.reversed()))
        assertEquals(before,w.snapshot())
        val slots=w.children(Workspace.NEW,Orientation.PORTRAIT).map{it.portrait}
        assertEquals((0 until 2000).toList(),slots)
        assertTrue(w.reconcile(apps.drop(1)))
        assertTrue(w.reconcile(apps))
        assertEquals(2000,w.children(Workspace.NEW,Orientation.PORTRAIT).size)
    }
    @Test fun rejectsHugeSlot(){
        val w=Workspace();w.reconcile(listOf(CatalogItem("app:a","A",null)))
        val old=w.snapshot();assertFalse(w.place("app:a",Workspace.NEW,Int.MAX_VALUE-2,Orientation.PORTRAIT));assertEquals(old,w.snapshot())
    }
    @Test fun rejectsTooDeep(){
        val w=Workspace();val items=w.snapshot().toMutableList()
        for(i in 0..Workspace.MAX_DEPTH)items.add(Entry("f"+i,Kind.FOLDER,"F",if(i==0)Workspace.NEW else "f"+(i-1),0,0))
        assertFalse(w.restore(items,true))
    }
}
