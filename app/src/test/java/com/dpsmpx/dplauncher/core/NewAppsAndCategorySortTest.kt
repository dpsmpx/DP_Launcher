package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class NewAppsAndCategorySortTest {
    @Test fun markUntilFirstLaunchAndHighlightDirectFolder(){
        val w=Workspace()
        val a=CatalogItem("a","A","Games","games")
        val b=CatalogItem("b","B","Games","games")
        val c=CatalogItem("c","C","Games","games")
        assertTrue(w.reconcile(listOf(a)))
        assertFalse(w.highlightsNew(a.id))
        assertTrue(w.reconcile(listOf(a,b,c)))
        assertTrue(w.highlightsNew(b.id))
        assertTrue(w.highlightsNew("category:games"))
        assertFalse(w.createFolder("folder:nested","Nested","category:games"))
        assertTrue(w.createFolder("folder:nested","Separate",Workspace.ROOT))
        assertTrue(w.moveInto(b.id,"folder:nested"))
        assertTrue(w.highlightsNew("folder:nested"))
        assertTrue(w.markOpened(b.id))
        assertFalse(w.highlightsNew("folder:nested"))
        assertTrue(w.highlightsNew("category:games"))
        assertTrue(w.markOpened(c.id))
        assertFalse(w.highlightsNew("category:games"))
    }
    @Test fun categorySortPreservesManualFoldersAndReservedSlots(){
        val w=Workspace()
        val a=CatalogItem("a","A",null)
        val b=CatalogItem("b","B",null)
        assertTrue(w.reconcile(listOf(a,b)))
        assertTrue(w.createFolder("folder:manual","Manual",Workspace.ROOT))
        assertTrue(w.moveInto(b.id,"folder:manual"))
        val known=listOf(a.copy(category="Games",categoryKey="games"),b.copy(category="Games",categoryKey="games"))
        assertTrue(w.sortByCategories(known,Orientation.PORTRAIT,20,mapOf(Orientation.PORTRAIT to setOf(2,3))))
        assertEquals("category:games",w.get("a")?.parent)
        assertEquals("folder:manual",w.get("b")?.parent)
        assertFalse(w.get("category:games")?.portrait in setOf(2,3))
        assertFalse(w.sortByCategories(known,Orientation.PORTRAIT,20))
    }
    @Test fun noNewFolderWhenWidgetOccupiesRemainingRootCapacity(){
        val w=Workspace()
        assertTrue(w.reconcile(emptyList()))
        val a=CatalogItem("a","A","Games","games")
        assertTrue(w.reconcile(listOf(a),rootCapacity=2,rootReserved=mapOf(Orientation.PORTRAIT to setOf(1))))
        assertEquals(Workspace.NEW,w.get("a")?.parent)
        assertTrue(w.highlightsNew(Workspace.NEW))
    }
}
