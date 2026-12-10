// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test
class ReinstallAndWebTest {
    private val a=CatalogItem("app:a","A",null)
    private val b=CatalogItem("app:b","B",null)
    @Test fun restorePosition(){
        val w=Workspace();assertTrue(w.reconcile(listOf(a,b)));assertTrue(w.moveInto(a.id,Workspace.ROOT))
        val old=w.get(a.id);assertTrue(w.reconcile(listOf(b)));assertNull(w.get(a.id));assertEquals(old,w.removedSnapshot().single())
        assertTrue(w.reconcile(listOf(a,b)));assertEquals(old?.copy(unopened=true),w.get(a.id));assertTrue(w.highlightsNew(a.id));assertTrue(w.removedSnapshot().isEmpty())
    }
    @Test fun occupiedGoesToNew(){
        val w=Workspace();w.reconcile(listOf(a,b));w.moveInto(a.id,Workspace.ROOT)
        w.reconcile(listOf(b));w.moveInto(b.id,Workspace.ROOT);w.reconcile(listOf(a,b))
        assertEquals(Workspace.NEW,w.get(a.id)?.parent);assertEquals(Workspace.ROOT,w.get(b.id)?.parent)
    }
    @Test fun disabledRestore(){
        val w=Workspace();w.reconcile(listOf(a));w.moveInto(a.id,Workspace.ROOT);w.reconcile(emptyList());w.restoreReinstalled=false
        w.reconcile(listOf(a));assertEquals(Workspace.NEW,w.get(a.id)?.parent)
    }
    @Test fun archivedReinstallKeepsFreeOrientationAndNeverBecomesVisible(){
        val w=Workspace()
        assertTrue(w.reconcile(listOf(a,b)))
        assertTrue(w.moveInto(a.id,Workspace.ARCHIVE))
        assertTrue(w.reconcile(listOf(b)))
        val prior=w.removedSnapshot().single()
        assertTrue(w.moveInto(b.id,Workspace.ARCHIVE))
        assertTrue(w.place(b.id,Workspace.ARCHIVE,1,Orientation.LANDSCAPE))
        assertTrue(w.reconcile(listOf(a,b)))
        val restored=requireNotNull(w.get(a.id))
        assertEquals(Workspace.ARCHIVE,restored.parent)
        assertEquals(1,restored.portrait)
        assertEquals(prior.landscape,restored.landscape)
        assertTrue(restored.unopened)
        assertTrue(w.removedSnapshot().isEmpty())
        assertTrue(w.searchEntries().isEmpty())
        w.includeHidden=true
        assertEquals(setOf(a.id,b.id),w.searchEntries().map{it.id}.toSet())
    }
    @Test fun migratedRemovalHistoryCannotExposeArchivedAppOnSlotCollision(){
        val w=Workspace()
        val folder=Entry("folder:legacy",Kind.FOLDER,"Archived group",Workspace.ARCHIVE,0,0)
        val live=Entry(b.id,Kind.APP,b.label,folder.id,0,0)
        assertTrue(w.restoreLegacy(w.snapshot()+listOf(folder,live),true))
        w.restoreRemoved(listOf(Entry(a.id,Kind.APP,a.label,folder.id,0,0)))
        assertEquals(Workspace.ARCHIVE,w.removedSnapshot().single().parent)
        assertTrue(w.reconcile(listOf(a,b)))
        assertTrue(w.isArchived(a.id))
        assertTrue(w.isArchived(b.id))
        assertEquals(1,w.get(a.id)?.portrait)
        assertEquals(1,w.get(a.id)?.landscape)
        assertTrue(w.searchEntries().isEmpty())
        val copy=Workspace()
        assertTrue(copy.restore(w.snapshot(),true))
        assertTrue(copy.isArchived(a.id))
    }
    @Test fun fullArchiveRejectsReinstallWithoutChangingState(){
        val w=Workspace()
        val full=(0..Workspace.MAX_SLOT).map{i->Entry("app:archive.$i",Kind.APP,"Archived $i",Workspace.ARCHIVE,i,i)}
        assertTrue(w.restore(w.snapshot()+full,true))
        w.restoreRemoved(listOf(Entry(a.id,Kind.APP,a.label,Workspace.ARCHIVE,0,0)))
        val entries=w.snapshot();val removed=w.removedSnapshot()
        val catalog=full.map{CatalogItem(it.id,it.label,null)}+a
        assertFalse(w.reconcile(catalog))
        assertSame(entries,w.snapshot())
        assertSame(removed,w.removedSnapshot())
        assertNull(w.get(a.id))
    }
    @Test fun explicitDisabledRestoreStillPlacesReinstallInNew(){
        val w=Workspace()
        assertTrue(w.reconcile(listOf(a)))
        assertTrue(w.moveInto(a.id,Workspace.ARCHIVE))
        assertTrue(w.reconcile(emptyList()))
        w.restoreReinstalled=false
        assertTrue(w.reconcile(listOf(a)))
        assertEquals(Workspace.NEW,w.get(a.id)?.parent)
    }
    @Test fun flatRestoreClearsLegacyMigrationMetadata(){
        val w=Workspace()
        val folder=Entry("folder:legacy",Kind.FOLDER,"Hidden",Workspace.ARCHIVE,0,0)
        assertTrue(w.restoreLegacy(w.snapshot()+folder,true))
        assertTrue(w.legacyFoldersMigrated)
        assertTrue(w.restore(w.snapshot(),true))
        assertFalse(w.legacyFoldersMigrated)
        w.restoreRemoved(listOf(Entry(a.id,Kind.APP,a.label,folder.id,0,0)))
        assertEquals(folder.id,w.removedSnapshot().single().parent)
    }
    @Test fun webValidation(){
        assertEquals("https://example.com/",WebLink.normalize("EXAMPLE.COM"))
        assertNull(WebLink.normalize("javascript:alert(1)"));assertNull(WebLink.normalize("https://u:p@example.com"))
        val w=Workspace();assertTrue(w.createWeb("Example","example.com"));assertFalse(w.createWeb("Duplicate","https://example.com/"))
        assertTrue(w.reconcile(emptyList()));val e=w.search("Example").single();assertEquals(Kind.WEB,e.kind)
        assertTrue(w.deleteShortcut(e.id));assertNull(w.get(e.id))
    }
    @Test fun pinnedIdentityAndLock(){
        val w=Workspace();assertTrue(w.addPinned("browser","id","Site"));assertTrue(w.addPinned("browser","id","Site"))
        assertEquals(1,w.snapshot().count{it.kind==Kind.PINNED});w.locked=true
        assertFalse(w.deleteShortcut(WebLink.pinnedId("browser","id")));assertFalse(w.createWeb("A","example.com"))
    }
}
