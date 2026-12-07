// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.ContextWrapper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.*
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AndroidPlacementTest{
    private fun withStore(action:(WorkspaceStore)->Unit){
        val base=InstrumentationRegistry.getInstrumentation().targetContext
        val temp=File(base.cacheDir,"qa-placement-"+java.util.UUID.randomUUID()).apply{mkdirs()}
        try{action(WorkspaceStore(object:ContextWrapper(base){override fun getFilesDir()=temp}))}
        finally{temp.deleteRecursively()}
    }
    @Test fun allCollisionStrategiesPersist(){
        withStore{store->
            for(mode in Collision.values()){
                val w=Workspace()
                assertTrue(w.reconcile(listOf(CatalogItem("app:a","A",null),CatalogItem("app:b","B",null),CatalogItem("app:c","C",null))))
                val original=w.children(Workspace.NEW,Orientation.PORTRAIT).map{it.id}
                val a=original[0];val b=original[1];val c=original[2]
                val landscape=w.snapshot().associate{it.id to it.landscape}
                w.collision=mode
                assertTrue(w.place(a,Workspace.NEW,1,Orientation.PORTRAIT))
                store.save(w)
                val restored=store.load()
                assertEquals(mode,restored.collision)
                assertEquals(1,restored.get(a)?.portrait)
                when(mode){
                    Collision.SWAP->{assertEquals(0,restored.get(b)?.portrait);assertEquals(2,restored.get(c)?.portrait)}
                    Collision.APPEND_DISPLACED->{assertEquals(3,restored.get(b)?.portrait);assertEquals(2,restored.get(c)?.portrait)}
                    Collision.SHIFT->{assertEquals(2,restored.get(b)?.portrait);assertEquals(3,restored.get(c)?.portrait)}
                }
                assertEquals(landscape,restored.snapshot().associate{it.id to it.landscape})
                assertEquals(w.snapshot(),restored.snapshot())
            }
        }
    }
    @Test fun nestedFolderDeletionPreservesSubtree(){
        withStore{store->
            val w=Workspace()
            assertTrue(w.reconcile(listOf(CatalogItem("app:a","A",null),CatalogItem("app:b","B",null))))
            assertTrue(w.mergeApps("app:a","app:b","outer","Outer"))
            assertTrue(w.createFolder("inner","Inner","outer"))
            assertTrue(w.moveInto("app:a","inner"))
            assertFalse(w.moveInto("outer","inner"))
            assertTrue(w.deleteFolder("outer"))
            store.save(w);val restored=store.load()
            assertNull(restored.get("outer"));assertEquals(Workspace.NEW,restored.get("inner")?.parent)
            assertEquals("inner",restored.get("app:a")?.parent)
            assertEquals(Workspace.NEW,restored.get("app:b")?.parent)
            assertEquals(2,restored.snapshot().count{it.kind==Kind.APP})
        }
    }
    @Test fun folderModesPersistAndRestore(){
        withStore{store->
            val w=Workspace();assertTrue(w.createFolder("one","One",Workspace.ROOT))
            assertTrue(w.setFolderModes("one",0));assertTrue(w.setFolderModes(Workspace.NEW,7))
            store.save(w);val restored=store.load()
            assertEquals(0,restored.get("one")?.folderModes)
            assertEquals(7,restored.get(Workspace.NEW)?.folderModes)
            assertNull(restored.get(Workspace.ARCHIVE)?.folderModes)
            assertEquals(w.snapshot(),restored.snapshot())
        }
    }
}
