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
    @Test fun flatFolderDeletionPreservesApps(){
        withStore{store->
            val w=Workspace()
            assertTrue(w.reconcile(listOf(CatalogItem("app:a","A",null),CatalogItem("app:b","B",null))))
            assertTrue(w.moveInto("app:b",Workspace.ROOT))
            assertTrue(w.mergeApps("app:a","app:b","outer","Outer"))
            assertFalse(w.createFolder("inner","Inner","outer"))
            assertTrue(w.createFolder("inner","Inner",Workspace.ROOT))
            assertTrue(w.moveInto("app:a","inner"))
            assertFalse(w.moveInto("outer","inner"))
            assertTrue(w.deleteFolder("outer"))
            store.save(w);val restored=store.load()
            assertNull(restored.get("outer"));assertEquals(Workspace.ROOT,restored.get("inner")?.parent)
            assertEquals("inner",restored.get("app:a")?.parent)
            assertEquals(Workspace.NEW,restored.get("app:b")?.parent)
            assertEquals(2,restored.snapshot().count{it.kind==Kind.APP})
        }
    }
    @Test fun legacyWorkspaceFileMigratesAndPersistsOnce(){
        val base=InstrumentationRegistry.getInstrumentation().targetContext
        val directory=File(base.cacheDir,"qa-flat-"+java.util.UUID.randomUUID()).apply{mkdirs()}
        try{
            val store=WorkspaceStore(object:ContextWrapper(base){override fun getFilesDir()=directory})
            val w=Workspace()
            assertTrue(w.createFolder("outer","Outer",Workspace.ROOT))
            assertTrue(w.createFolder("inner","Inner",Workspace.ROOT))
            assertTrue(w.reconcile(listOf(CatalogItem("app:a","A",null))))
            assertTrue(w.moveInto("app:a","inner"))
            val json=org.json.JSONObject(store.encodeWorkspace(w))
            val entries=json.getJSONArray("entries")
            for(i in 0 until entries.length()){
                val e=entries.getJSONObject(i)
                if(e.getString("id")=="inner")e.put("parent","outer").put("portrait",0).put("landscape",0)
            }
            val file=File(directory,"workspace.json")
            file.writeText(json.toString())
            val migrated=store.load()
            assertTrue(migrated.legacyFoldersMigrated)
            assertEquals(Workspace.ROOT,migrated.get("inner")?.parent)
            assertEquals("inner",migrated.get("app:a")?.parent)
            val persisted=file.readText()
            val again=store.load()
            assertFalse(again.legacyFoldersMigrated)
            assertEquals(migrated.snapshot(),again.snapshot())
            assertEquals(persisted,file.readText())
        }finally{directory.deleteRecursively()}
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
    @Test fun alphabeticalOperationsPersist(){
        withStore{store->
            val w=Workspace()
            assertTrue(w.reconcile(listOf(CatalogItem("app:z","Zulu",null),CatalogItem("app:a","alpha",null),CatalogItem("app:b","Beta",null))))
            assertTrue(w.createFolder("nested","Separate",Workspace.ROOT))
            assertTrue(w.extractAppsToDesktop(Workspace.NEW,Orientation.PORTRAIT,locale=java.util.Locale.ENGLISH))
            assertTrue(w.place("app:z",Workspace.ROOT,5,Orientation.PORTRAIT))
            assertTrue(w.sortDesktopApps(Orientation.PORTRAIT,locale=java.util.Locale.ENGLISH))
            store.save(w)
            val restored=store.load()
            assertEquals(listOf("app:a","app:b","app:z"),restored.children(Workspace.ROOT,Orientation.PORTRAIT).filter{it.kind==Kind.APP}.map{it.id})
            assertEquals(w.snapshot(),restored.snapshot())
            assertEquals(Workspace.ROOT,restored.get("nested")?.parent)
        }
    }
}
