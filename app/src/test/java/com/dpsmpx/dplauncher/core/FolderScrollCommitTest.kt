// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class FolderScrollCommitTest{
    private val p=Orientation.PORTRAIT
    private val l=Orientation.LANDSCAPE
    private fun fixture():Workspace=Workspace().apply{
        check(reconcile(listOf(CatalogItem("app:a","A",null),CatalogItem("app:b","B",null))))
        check(createFolder("folder:a","A",ROOT))
        check(createFolder("folder:b","B",ROOT))
        check(moveInto("app:a","folder:a"))
        check(moveInto("app:b","folder:b"))
        val grid=GridMetrics(5,8,48,0)
        check(setFolderPanel("folder:a",p,GridRectangle(6,2,2),grid))
        check(setFolderPanel("folder:b",p,GridRectangle(8,2,2),grid))
        check(setFolderPanel("folder:a",l,GridRectangle(6,2,2),grid))
    }
    private companion object{const val ROOT=Workspace.ROOT}
    private fun a(o:Orientation=p,offset:Int=7)=FolderScrollUpdate("folder:a",o,"app:a",0,offset)
    private fun b()=FolderScrollUpdate("folder:b",p,"app:b",0,9)
    @Test fun batchSavesOnceWithBothFoldersAndOrientations(){
        val w=fixture();var saves=0
        val search=w.searchEntries()
        val before=w.snapshot()
        assertTrue(FolderScrollCommit.apply(w,listOf(a(),b(),a(l,12))){
            saves++
            assertEquals(7,w.get("folder:a")?.panel(p)?.offsetDp)
            assertEquals(9,w.get("folder:b")?.panel(p)?.offsetDp)
            assertEquals(12,w.get("folder:a")?.panel(l)?.offsetDp)
            true
        })
        assertEquals(1,saves)
        assertSame(search,w.searchEntries())
        assertEquals(0,before.single{it.id=="folder:a"}.panel(p)?.offsetDp)
        assertTrue(w.initialized)
    }
    @Test fun invalidNoOpAndEmptyBatchesNeverWrite(){
        val w=fixture()
        val invalid=listOf(a(offset=-1),a().copy(firstId="app:b"),b().copy(orientation=l),a().copy(folder="missing"))
        val snapshot=w.snapshot()
        assertTrue(FolderScrollCommit.apply(w,invalid){error("invalid must not write")})
        assertTrue(FolderScrollCommit.apply(w,emptyList()){error("empty must not write")})
        assertSame(snapshot,w.snapshot())
        assertTrue(FolderScrollCommit.apply(w,listOf(a())+invalid){true})
        val committed=w.snapshot()
        assertTrue(FolderScrollCommit.apply(w,listOf(a())+invalid){error("unchanged must not write")})
        assertSame(committed,w.snapshot())
    }
    @Test fun failedSaveRollsBackAllUpdatesAndKeepsSettings(){
        val w=fixture()
        w.locked=true;w.showNew=false;w.includeHidden=true
        val before=w.snapshot();val removed=w.removedSnapshot()
        var attempts=0
        assertFalse(FolderScrollCommit.apply(w,listOf(a(),b(),a(l))){attempts++;false})
        assertEquals(1,attempts)
        assertEquals(before,w.snapshot())
        assertSame(removed,w.removedSnapshot())
        assertTrue(w.locked);assertFalse(w.showNew);assertTrue(w.includeHidden)
        assertTrue(w.initialized)
        assertTrue(FolderScrollCommit.apply(w,listOf(a(),b())){true})
    }
}
