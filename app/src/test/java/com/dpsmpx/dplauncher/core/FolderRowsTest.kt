// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test
class FolderRowsTest{
    @Test fun groupedRowsPreserveHierarchy(){
        val w=Workspace()
        val apps=(0 until 13).map{CatalogItem("app:"+it,"App "+it,null)}
        assertTrue(w.reconcile(apps))
        assertTrue(w.createFolder("inner","Nested",Workspace.NEW))
        assertTrue(w.moveInto("app:0","inner"))
        val before=w.snapshot()
        val rows=FolderRows.build(w,Workspace.NEW,Orientation.PORTRAIT,5)
        assertEquals(listOf(Workspace.NEW,"inner"),rows.filterIsInstance<FolderRow.Header>().map{it.folder.id})
        val ids=rows.filterIsInstance<FolderRow.Icons>().flatMap{it.entries}.map{it.id}
        assertEquals(13,ids.distinct().size);assertEquals(13,ids.size)
        assertTrue(rows.filterIsInstance<FolderRow.Icons>().all{it.entries.size<=5})
        assertEquals(before,w.snapshot())
    }
    @Test fun archiveDoesNotLeakIntoNew(){
        val w=Workspace();w.reconcile(listOf(CatalogItem("app:a","A",null)))
        w.moveInto("app:a",Workspace.ARCHIVE)
        assertTrue(FolderRows.build(w,Workspace.NEW,Orientation.PORTRAIT,4).isEmpty())
        assertEquals(2,FolderRows.build(w,Workspace.ARCHIVE,Orientation.PORTRAIT,4).size)
    }
    @Test fun emptyOrMissingFolder(){val w=Workspace();assertTrue(FolderRows.build(w,"missing",Orientation.PORTRAIT,5).isEmpty());assertTrue(FolderRows.build(w,Workspace.NEW,Orientation.PORTRAIT,5).isEmpty())}
}
