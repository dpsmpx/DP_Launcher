package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test
class FolderPanelVisibilityTest {
    @Test fun hiddenNewDoesNotExpandButItsAnchorIsReserved(){
        val w=Workspace();val o=Orientation.PORTRAIT;val grid=GridMetrics(5,6,48,0)
        assertTrue(w.setFolderPanel(Workspace.NEW,o,GridRectangle(0,2,2),grid))
        assertEquals(1,FolderPanelGeometry.plan(w.snapshot(),o,grid).expanded.size)
        assertTrue(FolderPanelGeometry.plan(w.snapshot(),o,grid,hidden=setOf(Workspace.NEW)).expanded.isEmpty())
        assertFalse(w.setFolderPanel(Workspace.ARCHIVE,o,GridRectangle(0,2,2),grid))
    }
}
