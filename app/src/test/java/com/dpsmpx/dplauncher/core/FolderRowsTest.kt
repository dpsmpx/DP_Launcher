// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test
class FolderRowsTest{
    @Test fun compactRowsPreserveSingleFolderPlacement(){
        val w=Workspace()
        val apps=(0 until 13).map{CatalogItem("app:"+it,"App "+it,null)}
        assertTrue(w.reconcile(apps))
        assertTrue(w.createFolder("other","Other",Workspace.ROOT))
        assertTrue(w.moveInto("app:0","other"))
        val before=w.snapshot()
        val rows=FolderRows.build(w,Workspace.NEW,Orientation.PORTRAIT,5)
        assertEquals(listOf(Workspace.NEW),rows.filterIsInstance<FolderRow.Header>().map{it.folder.id})
        val ids=rows.filterIsInstance<FolderRow.Icons>().flatMap{it.entries}.map{it.id}
        assertEquals(12,ids.distinct().size);assertEquals(12,ids.size)
        assertFalse("app:0" in ids)
        assertTrue(rows.filterIsInstance<FolderRow.Icons>().all{it.entries.size<=5})
        assertEquals(before,w.snapshot())
    }
    @Test fun cachedRowsRespectGeometryVisibilityAndMutations(){
        val w=Workspace()
        val f=Entry("folder:rows",Kind.FOLDER,"Folder",Workspace.ROOT,1,1)
        val a=Entry("app:a",Kind.APP,"A",f.id,0,1)
        val b=Entry("profile:fixture:10:b",Kind.APP,"B",f.id,1,0)
        assertTrue(w.restore(w.snapshot()+listOf(f,a,b),true))
        val first=w.folderRows(f.id,Orientation.PORTRAIT,2)
        assertSame(first,w.folderRows(f.id,Orientation.PORTRAIT,2))
        assertEquals(listOf(a),first.filterIsInstance<FolderRow.Icons>().flatMap{it.entries})
        assertTrue(runCatching{(first as MutableList<FolderRow>).clear()}.isFailure)
        val icons=first.filterIsInstance<FolderRow.Icons>().single().entries
        assertTrue(runCatching{(icons as MutableList<Entry>).clear()}.isFailure)
        w.visibleProfileApps=setOf(b.id)
        assertEquals(listOf(a,b),w.folderRows(f.id,Orientation.PORTRAIT,2).filterIsInstance<FolderRow.Icons>().flatMap{it.entries})
        assertEquals(listOf(b,a),w.folderRows(f.id,Orientation.LANDSCAPE,2).filterIsInstance<FolderRow.Icons>().flatMap{it.entries})
        assertEquals(2,w.folderRows(f.id,Orientation.PORTRAIT,1).filterIsInstance<FolderRow.Icons>().size)
        assertTrue(w.rename(f.id,"Renamed"))
        assertEquals("Renamed",w.folderRows(f.id,Orientation.PORTRAIT,2).filterIsInstance<FolderRow.Header>().single().folder.label)
        assertTrue(w.moveInto(a.id,Workspace.NEW))
        assertEquals(listOf(b),w.folderRows(f.id,Orientation.PORTRAIT,2).filterIsInstance<FolderRow.Icons>().flatMap{it.entries})
        w.visibleProfileApps=emptySet()
        assertTrue(w.folderRows(f.id,Orientation.PORTRAIT,2).isEmpty())
    }
    @Test fun archiveDoesNotLeakIntoNew(){
        val w=Workspace();w.reconcile(listOf(CatalogItem("app:a","A",null)))
        w.moveInto("app:a",Workspace.ARCHIVE)
        assertTrue(FolderRows.build(w,Workspace.NEW,Orientation.PORTRAIT,4).isEmpty())
        assertEquals(2,FolderRows.build(w,Workspace.ARCHIVE,Orientation.PORTRAIT,4).size)
    }
    @Test fun emptyOrMissingFolder(){val w=Workspace();assertTrue(FolderRows.build(w,"missing",Orientation.PORTRAIT,5).isEmpty());assertTrue(FolderRows.build(w,Workspace.NEW,Orientation.PORTRAIT,5).isEmpty())}
}
