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
