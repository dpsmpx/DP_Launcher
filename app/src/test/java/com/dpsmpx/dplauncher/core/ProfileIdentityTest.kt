// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test
class ProfileIdentityTest{
    private val scope=ProfileIdentity.scope("12345678-1234-1234-1234-123456789abc",12)
    private val work=CatalogItem(scope+"com.example","Example work",null)
    private val personal=CatalogItem("app:com.example","Example personal",null)
    @Test fun independentIdentities(){
        val w=Workspace();assertTrue(w.reconcile(listOf(work,personal)))
        w.visibleProfileApps=setOf(work.id)
        assertEquals(2,w.search("Example").size)
        assertNotEquals(w.get(work.id)?.portrait,w.get(personal.id)?.portrait)
    }
    @Test fun unavailableProfileRetainsPlacement(){
        val w=Workspace();w.reconcile(listOf(work,personal));val saved=checkNotNull(w.get(work.id))
        assertTrue(w.reconcile(listOf(personal),authoritativeScopes=setOf(ProfileIdentity.PERSONAL)))
        assertEquals(saved,w.get(work.id));assertFalse(w.visible(saved))
        assertEquals(listOf(personal.id),w.search("Example").map{it.id})
        assertTrue(w.reconcile(listOf(work,personal),authoritativeScopes=setOf(scope,ProfileIdentity.PERSONAL)))
        w.visibleProfileApps=setOf(work.id);assertEquals(saved,w.get(work.id));assertTrue(w.visible(saved))
    }
    @Test fun scopedRemovalAndTemporaryPreservation(){
        val w=Workspace();w.reconcile(listOf(work,personal))
        assertTrue(w.reconcile(listOf(personal),authoritativeScopes=setOf(scope),preserveIds=setOf(work.id)))
        assertNotNull(w.get(work.id))
        assertTrue(w.reconcile(listOf(personal),authoritativeScopes=setOf(scope)))
        assertNull(w.get(work.id));assertTrue(w.removedSnapshot().any{it.id==work.id})
    }
    @Test fun hiddenSlotCannotBeDisplaced(){
        val w=Workspace();w.reconcile(listOf(work,personal))
        val old=w.snapshot();val slot=w.get(work.id)!!.portrait
        for(c in Collision.values()){w.collision=c;assertFalse(w.place(personal.id,Workspace.NEW,slot,Orientation.PORTRAIT));assertEquals(old,w.snapshot())}
    }
    @Test fun hiddenExcludedFromDockAndFolderRows(){
        val w=Workspace();w.reconcile(listOf(work,personal))
        assertTrue(DockPolicy.entries(w,DockMode.MANUAL,listOf(work.id),emptyMap(),4).isEmpty())
        assertEquals(listOf(personal.id),FolderRows.build(w,Workspace.NEW,Orientation.PORTRAIT,4).filterIsInstance<FolderRow.Icons>().flatMap{it.entries}.map{it.id})
    }
}
