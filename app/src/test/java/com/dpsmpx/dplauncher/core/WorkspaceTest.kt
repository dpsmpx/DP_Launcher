// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test
class WorkspaceTest {
    private val p=Orientation.PORTRAIT
    private val l=Orientation.LANDSCAPE
    private fun w()=Workspace().apply { assertTrue(reconcile(listOf(CatalogItem("app:a","Alpha",null),CatalogItem("app:b","Beta",null),CatalogItem("app:c","Gamma",null)))) }
    @Test fun initialAndNewApps(){val w=Workspace();assertTrue(w.reconcile(listOf(CatalogItem("app:a","A","Games"))));assertEquals("category:Games",w.get("app:a")!!.parent);assertTrue(w.reconcile(listOf(CatalogItem("app:a","A","Games"),CatalogItem("app:b","B","Games"))));assertEquals(Workspace.NEW,w.get("app:b")!!.parent)}
    @Test fun separateCoordinates(){val w=w();assertTrue(w.place("app:a",Workspace.NEW,1,p));assertEquals(1,w.get("app:a")!!.portrait);assertEquals(0,w.get("app:a")!!.landscape);assertEquals(0,w.get("app:b")!!.portrait)}
    @Test fun shiftAndAppend(){val w=w();w.collision=Collision.SHIFT;assertTrue(w.place("app:c",Workspace.NEW,0,p,3));assertEquals(0,w.get("app:c")!!.portrait);assertEquals(2,w.get("app:b")!!.portrait);w.collision=Collision.APPEND_DISPLACED;val before=w.snapshot();assertFalse(w.place("app:c",Workspace.NEW,1,p,3));assertEquals(before,w.snapshot())}
    @Test fun mergeAndFolderDelete(){val w=w();assertFalse(w.mergeApps("app:a","app:b","folder:x","X"));assertTrue(w.moveInto("app:b",Workspace.ROOT));assertTrue(w.mergeApps("app:a","app:b","folder:x","X"));assertFalse(w.createFolder("folder:y","Y","folder:x"));assertTrue(w.createFolder("folder:y","Y",Workspace.ROOT));assertFalse(w.moveInto("folder:x","folder:y"));assertTrue(w.deleteFolder("folder:x"));assertEquals(Workspace.ROOT,w.get("folder:y")!!.parent);assertEquals(Workspace.NEW,w.get("app:a")!!.parent)}
    @Test fun hiddenNewIsNotDeleted(){val w=w();assertTrue(w.deleteFolder(Workspace.NEW));assertFalse(w.showNew);assertNotNull(w.get("app:a"));assertFalse(w.children(Workspace.ROOT,p).any{it.id==Workspace.NEW});assertTrue(w.setNewVisible(true));assertTrue(w.children(Workspace.ROOT,p).any{it.id==Workspace.NEW})}
    @Test fun lockAndCatalog(){val w=w();w.locked=true;assertFalse(w.moveInto("app:a",Workspace.ARCHIVE));assertFalse(w.deleteFolder(Workspace.NEW));assertTrue(w.reconcile(listOf(CatalogItem("app:d","Delta",null))));assertNotNull(w.get("app:d"));assertNull(w.get("app:a"))}
    @Test fun searchArchive(){val w=w();assertTrue(w.moveInto("app:a",Workspace.ARCHIVE));assertTrue(w.search("alpha").isEmpty());w.includeHidden=true;assertEquals("app:a",w.search("ALP").single().id)}
    @Test fun invalidRestoreDoesNotReplace(){val w=w();val old=w.snapshot();assertFalse(w.restore(old+old.first(),true));assertEquals(old,w.snapshot())}
}
