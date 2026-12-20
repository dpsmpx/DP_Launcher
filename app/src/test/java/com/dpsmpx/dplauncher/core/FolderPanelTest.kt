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
    @Test fun scrollUpdatesOnlyAffectedProjectionsAndKeepsSearchSnapshot(){
        val w=fixture()
        val id="folder:a"
        assertTrue(w.createFolder("folder:b","Other",ROOT))
        assertTrue(w.reconcile(listOf(CatalogItem("a","A",null),CatalogItem("b","B",null),CatalogItem("c","C",null))))
        assertTrue(w.moveInto("c","folder:b"))
        assertTrue(w.setFolderPanel(id,p,GridRectangle(6,2,2),grid))
        val before=w.snapshot()
        val search=w.searchEntries()
        val children=w.children(id,p)
        val root=w.children(ROOT,p)
        val rows=w.folderRows(id,p,2)
        val other=w.folderRows("folder:b",p,2)
        assertTrue(w.rememberFolderScroll(id,p,"b",1,7))
        assertNotSame(before,w.snapshot())
        assertNull(before.single{it.id==id}.panel(p)?.firstId)
        assertEquals("b",w.get(id)?.panel(p)?.firstId)
        assertSame(search,w.searchEntries())
        assertSame(children,w.children(id,p))
        assertSame(other,w.folderRows("folder:b",p,2))
        assertNotSame(root,w.children(ROOT,p))
        val updated=w.folderRows(id,p,2)
        assertNotSame(rows,updated)
        assertEquals("b",updated.filterIsInstance<FolderRow.Header>().single().folder.panel(p)?.firstId)
        val committed=w.snapshot()
        assertFalse(w.rememberFolderScroll(id,p,"b",1,7))
        assertFalse(w.rememberFolderScroll(id,p,"c",1,7))
        assertFalse(w.rememberFolderScroll(id,p,"b",1,-1))
        assertSame(committed,w.snapshot())
        assertSame(updated,w.folderRows(id,p,2))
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
    @Test fun noActivePanelsSkipOccupancyForPlainHiddenAndOtherOrientationEntries(){
        val ordinary=(1..2000).map{Entry("app:$it",Kind.APP,"App",ROOT,it,it)}
        val folder=Entry("folder:x",Kind.FOLDER,"Panel",ROOT,0,0,portraitPanel=FolderPanel(2,2))
        val entries=ordinary+folder+folder.copy(id="nested",parent=folder.id,landscapePanel=FolderPanel(2,2))
        val empty=FolderPanelGeometry.plan(ordinary,p,grid)
        assertTrue(empty.expanded.isEmpty()&&empty.collapsed.isEmpty())
        assertSame(empty,FolderPanelGeometry.plan(entries,l,grid))
        assertSame(empty,FolderPanelGeometry.plan(entries,p,grid,hidden=setOf(folder.id)))
        assertEquals(setOf(folder.id),FolderPanelGeometry.plan(entries,p,grid).collapsed)
    }

    @Test fun onlyCandidatesAreSortedButAllRootSlotsAndWidgetCellsBlockPanels(){
        val first=Entry("folder:first",Kind.FOLDER,"First",ROOT,1,1,portraitPanel=FolderPanel(2,2))
        val later=first.copy(id="folder:later",portrait=5)
        val other=first.copy(id="folder:other",portrait=13)
        val entries=listOf(other,later,first)
        val plan=FolderPanelGeometry.plan(entries,p,grid,widgetSlots=setOf(19))
        assertEquals(listOf(first.id),plan.expanded.map{it.id})
        assertEquals(setOf(later.id,other.id),plan.collapsed)
        val hidden=Entry(Workspace.NEW,Kind.FOLDER,"New",ROOT,2,2,portraitPanel=FolderPanel(2,2))
        val blocked=FolderPanelGeometry.plan(entries+hidden,p,grid,hidden=setOf(Workspace.NEW))
        assertEquals(listOf(later.id,other.id),blocked.expanded.map{it.id})
        assertEquals(setOf(first.id),blocked.collapsed)
    }
    @Test fun invalidDesiredPanelsStillCollapseAndArchiveNeverReservesSpace(){
        val e=Entry("folder:x",Kind.FOLDER,"Panel",ROOT,0,0,portraitPanel=FolderPanel(2,1))
        val archive=e.copy(id=Workspace.ARCHIVE,portrait=1)
        val invalid=e.copy(id="not-folder",kind=Kind.APP,portrait=4)
        val plan=FolderPanelGeometry.plan(listOf(archive,invalid,e),p,grid)
        assertEquals(listOf(e.id),plan.expanded.map{it.id})
        assertEquals(setOf(invalid.id),plan.collapsed)
    }
}
