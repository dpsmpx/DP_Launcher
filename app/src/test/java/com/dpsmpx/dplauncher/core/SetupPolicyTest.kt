package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test
class SetupPolicyTest {
    @Test fun onlyFreshNormalLaunchOrPending(){
        assertTrue(SetupPolicy.shouldOffer(false,false,true))
        assertFalse(SetupPolicy.shouldOffer(true,false,true))
        assertFalse(SetupPolicy.shouldOffer(false,true,true))
        assertFalse(SetupPolicy.shouldOffer(false,false,false))
        assertTrue(SetupPolicy.shouldOffer(true,false,false,true))
    }
    @Test fun disabledAutomaticCategoriesKeepAppsInNew(){
        val w=Workspace()
        val a=CatalogItem("a","A","Games","games")
        val b=CatalogItem("b","B","Games","games")
        assertTrue(w.reconcile(listOf(a),autoCategories=false))
        assertEquals(Workspace.NEW,w.get("a")?.parent)
        assertTrue(w.reconcile(listOf(a,b),autoCategories=false))
        assertEquals(Workspace.NEW,w.get("b")?.parent)
        assertTrue(w.highlightsNew("b"))
        assertTrue(w.sortByCategories(listOf(a,b),Orientation.PORTRAIT,20))
        assertEquals("category:games",w.get("b")?.parent)
    }
    @Test fun densityPresetsRespectBounds(){
        for((cell,icon) in SetupPolicy.densities){assertTrue(cell in 40..72);assertTrue(icon in 20..40)}
        assertEquals(1,SetupPolicy.densityIndex(48,32))
    }
}
