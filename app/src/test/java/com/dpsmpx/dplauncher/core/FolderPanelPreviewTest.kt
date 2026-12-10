package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test
class FolderPanelPreviewTest {
    @Test fun previewIsPureAndCollapsePreservesChildren(){
        val w=Workspace();val o=Orientation.PORTRAIT;val m=GridMetrics(5,6,48,0)
        assertTrue(w.reconcile(listOf(CatalogItem("a","A",null))))
        assertTrue(w.createFolder("folder:a","A",Workspace.ROOT))
        assertTrue(w.moveInto("a","folder:a"))
        assertTrue(w.setFolderPanel("folder:a",o,GridRectangle(1,2,2),m))
        val before=w.snapshot()
        val candidate=FolderPanelGeometry.proposed(before,"folder:a",o,GridRectangle(1,1,1),m)
        assertNotNull(candidate);assertNull(candidate?.panel(o))
        assertEquals(before,w.snapshot())
        assertNull(FolderPanelGeometry.proposed(before,"folder:a",o,GridRectangle(1,3,2),m,setOf(3)))
        assertTrue(w.setFolderPanel("folder:a",o,GridRectangle(1,1,1),m))
        assertEquals("folder:a",w.get("a")?.parent)
        assertEquals(before.map{it.id}.toSet(),w.snapshot().map{it.id}.toSet())
    }
}
