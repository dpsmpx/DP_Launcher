package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class FolderPanelTest {
    private val p=Orientation.PORTRAIT
    private val l=Orientation.LANDSCAPE
    private val grid=GridMetrics(5,6,48,0)
    private fun fixture():Workspace=Workspace().apply{
        check(reconcile(listOf(CatalogItem("a","A",null),CatalogItem("b","B",null))))
        check(createFolder("folder:a","A",ROOT))
        check(moveInto("a","folder:a"))
        check(moveInto("b","folder:a"))
    }
    private companion object{const val ROOT=Workspace.ROOT}
    @Test fun expandAndCollapseSameIdentityWithoutDuplicatingChildren(){
        val w=fixture();val before=w.snapshot().map{it.id}.toSet()
        assertTrue(w.setFolderPanel("folder:a",p,GridRectangle(1,2,3),grid))
        assertEquals(FolderPanel(2,3),w.get("folder:a")?.panel(p))
        assertNull(w.get("folder:a")?.panel(l))
        assertEquals(setOf(1,2,6,7,11,12),FolderPanelGeometry.plan(w.snapshot(),p,grid).reserved(5))
        assertTrue(w.setFolderPanel("folder:a",p,GridRectangle(1,1,1),grid))
        assertNull(w.get("folder:a")?.panel(p))
        assertEquals(before,w.snapshot().map{it.id}.toSet())
        assertEquals(listOf("a","b"),w.children("folder:a",p).map{it.id})
    }
    @Test fun independentOrientationAndScrollAnchor(){
        val w=fixture()
        assertTrue(w.setFolderPanel("folder:a",p,GridRectangle(1,2,3),grid))
        assertTrue(w.setFolderPanel("folder:a",l,GridRectangle(6,3,2),grid))
        assertTrue(w.rememberFolderScroll("folder:a",p,"b",1,7))
        val folder=requireNotNull(w.get("folder:a"))
        assertEquals(1 to 7,folder.panel(p)?.resolve(w.children(folder.id,p)))
        assertEquals(FolderPanel(3,2),folder.panel(l))
        assertFalse(w.rememberFolderScroll(folder.id,p,"other",1,0))
        w.locked=true
        assertTrue(w.rememberFolderScroll(folder.id,p,"a",0,3))
        assertFalse(w.setFolderPanel(folder.id,p,GridRectangle(1,1,1),grid))
    }
    @Test fun rejectWidgetAndHiddenAnchorCollisionsAndPreserveLayout(){
        val w=fixture()
        assertTrue(w.createFolder("folder:b","B",ROOT))
        val before=w.snapshot()
        assertFalse(w.setFolderPanel("folder:a",p,GridRectangle(1,2,2),grid))
        assertFalse(w.setFolderPanel("folder:a",p,GridRectangle(6,2,2),grid,setOf(7)))
        assertFalse(w.setFolderPanel("folder:a",p,GridRectangle(4,2,1),grid))
        assertEquals(before,w.snapshot())
    }
    @Test fun fallbackAndRestoreWithoutMutatingDesiredPanel(){
        val w=fixture()
        assertTrue(w.setFolderPanel("folder:a",p,GridRectangle(1,3,2),grid))
        val before=w.snapshot()
        val narrow=grid.copy(columns=2)
        assertEquals(setOf("folder:a"),FolderPanelGeometry.plan(before,p,narrow).collapsed)
        assertEquals(setOf("folder:a"),FolderPanelGeometry.plan(before,p,grid,setOf(2)).collapsed)
        assertEquals(1,FolderPanelGeometry.plan(before,p,grid).expanded.size)
        assertEquals(before,w.snapshot())
    }
    @Test fun resizingCannotDisplaceAnotherExpandedFolder(){
        val w=fixture()
        assertTrue(w.createFolder("folder:b","B",ROOT))
        assertTrue(w.setFolderPanel("folder:b",p,GridRectangle(3,2,2),grid))
        assertTrue(w.setFolderPanel("folder:a",p,GridRectangle(1,2,2),grid))
        assertFalse(w.setFolderPanel("folder:a",p,GridRectangle(1,4,2),grid))
        assertEquals(2,FolderPanelGeometry.plan(w.snapshot(),p,grid).expanded.size)
    }
    @Test fun fourEdgeDraftsKeepOppositeEdgeAndClampToOne(){
        val rect=GridRectangle(6,2,2)
        assertEquals(GridRectangle(5,3,2),RectangleDraft.resize(rect,grid,GridEdge.LEFT,-1))
        assertEquals(GridRectangle(1,2,3),RectangleDraft.resize(rect,grid,GridEdge.TOP,-1))
        assertEquals(GridRectangle(6,3,2),RectangleDraft.resize(rect,grid,GridEdge.RIGHT,1))
        assertEquals(GridRectangle(6,2,3),RectangleDraft.resize(rect,grid,GridEdge.BOTTOM,1))
        assertEquals(GridRectangle(7,1,2),RectangleDraft.resize(rect,grid,GridEdge.LEFT,999))
        assertEquals(GridRectangle(11,2,1),RectangleDraft.resize(rect,grid,GridEdge.TOP,999))
        assertEquals(GridRectangle(6,1,2),RectangleDraft.resize(rect,grid,GridEdge.RIGHT,-999))
        assertEquals(GridRectangle(6,2,1),RectangleDraft.resize(rect,grid,GridEdge.BOTTOM,-999))
    }
    @Test fun widgetAndFolderShareGeometry(){
        val rect=WidgetGridCell(123,6,2,2)
        assertEquals(GridRectangle(6,2,2),rect.rectangle())
        assertEquals(WidgetGridCell(123,5,3,2),WidgetGridDraft.resizeEdge(rect,grid,GridEdge.LEFT,-1))
        assertFalse(rect.rectangle().free(grid,setOf(12)))
        assertFalse(GridRectangle(10000,2,2).fits(GridMetrics(5,3000,48,0)))
    }
}
