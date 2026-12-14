// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class RecommendationArchiveTest{
    private fun workspace()=Workspace().apply{
        assertTrue(reconcile(listOf("a","b","c","d").map{CatalogItem("app:"+it,it,null)}))
    }
    @Test fun batchMatchesSequentialPlacementWithSparseArchiveInBothOrientations(){
        val batch=workspace()
        assertTrue(batch.moveInto("app:d",Workspace.ARCHIVE))
        assertTrue(batch.place("app:d",Workspace.ARCHIVE,3,Orientation.PORTRAIT))
        assertTrue(batch.place("app:d",Workspace.ARCHIVE,1,Orientation.LANDSCAPE))
        val sequential=Workspace().apply{assertTrue(restore(batch.snapshot(),true))}
        val ids=listOf("app:c","app:a")
        assertTrue(ids.all{sequential.moveInto(it,Workspace.ARCHIVE)})
        assertTrue(batch.archiveRecommended(ids))
        assertEquals(sequential.snapshot(),batch.snapshot())
        assertFalse(batch.isArchived("app:b"))
    }
    @Test fun staleUnknownOrDuplicateIdsDoNotChangeAnyEntry(){
        val w=workspace()
        val before=w.snapshot()
        for(ids in listOf(emptyList(),listOf("app:a","app:a"),listOf("app:a","missing"),listOf("app:a",Workspace.NEW))){
            assertFalse(w.archiveRecommended(ids))
            assertEquals(before,w.snapshot())
        }
    }
    @Test fun lockedWorkspaceRejectsEntireSelection(){
        val w=workspace()
        w.locked=true
        val before=w.snapshot()
        assertFalse(w.archiveRecommended(listOf("app:a","app:b")))
        assertEquals(before,w.snapshot())
        assertTrue(w.locked)
    }
    @Test fun alreadyArchivedEntryRejectsEntireSelection(){
        val w=workspace()
        assertTrue(w.moveInto("app:b",Workspace.ARCHIVE))
        val before=w.snapshot()
        assertFalse(w.archiveRecommended(listOf("app:a","app:b")))
        assertEquals(before,w.snapshot())
    }
    @Test fun hiddenSecondaryProfileCannotBeArchivedByStaleSelection(){
        val w=workspace()
        val foreign="profile:999:example.app"
        assertTrue(w.restore(w.snapshot()+Entry(foreign,Kind.APP,"Foreign",Workspace.NEW,50,50),true))
        assertFalse(w.visible(w.get(foreign)!!))
        val before=w.snapshot()
        assertFalse(w.archiveRecommended(listOf("app:a",foreign)))
        assertEquals(before,w.snapshot())
    }
    @Test fun insufficientArchiveSpaceRollsBackWholeSelectionInEitherOrientation(){
        for(orientation in Orientation.values()){
            val w=workspace()
            // Exactly one free slot in one orientation, two in the other.
            val occupied=(0 until Workspace.MAX_SLOT).map{n->
                Entry("app:archive$n",Kind.APP,"Archived $n",Workspace.ARCHIVE,
                    if(orientation==Orientation.PORTRAIT)n else n+1,
                    if(orientation==Orientation.LANDSCAPE)n else n+1)
            }
            assertTrue(w.restore(w.snapshot()+occupied,true))
            val before=w.snapshot()
            assertFalse(w.archiveRecommended(listOf("app:a","app:b")))
            assertEquals(before,w.snapshot())
        }
    }
}
