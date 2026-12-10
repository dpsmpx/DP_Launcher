package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class OfflinePlacementTest {
    @Test fun existingAndNewPackagesUseStableCategory(){
        val w=Workspace()
        val a=CatalogItem("com.example.first","First","Games","games")
        val b=CatalogItem("com.example.second","Second","Игры","games")
        assertTrue(w.reconcile(listOf(a)))
        assertEquals("category:games",w.get(a.id)?.parent)
        assertTrue(w.reconcile(listOf(a,b)))
        assertEquals("category:games",w.get(b.id)?.parent)
        assertEquals("Games",w.get("category:games")?.label)
    }
    @Test fun unknownAndFullDesktopGoToNew(){
        val w=Workspace()
        val a=CatalogItem("com.example.unknown","Unknown",null)
        val b=CatalogItem("com.example.new","New","Games","games")
        assertTrue(w.reconcile(listOf(a),rootCapacity=1))
        assertTrue(w.reconcile(listOf(a,b),rootCapacity=1))
        assertEquals(Workspace.NEW,w.get(b.id)?.parent)
        assertEquals(Workspace.NEW,w.get(a.id)?.parent)
    }
    @Test fun legacyFolderIsReused(){
        val w=Workspace()
        val a=CatalogItem("com.example.first","First","Games")
        val b=CatalogItem("com.example.second","Second","Games","games")
        assertTrue(w.reconcile(listOf(a)))
        assertTrue(w.reconcile(listOf(a,b)))
        assertEquals("category:Games",w.get(b.id)?.parent)
        assertNull(w.get("category:games"))
    }
}
