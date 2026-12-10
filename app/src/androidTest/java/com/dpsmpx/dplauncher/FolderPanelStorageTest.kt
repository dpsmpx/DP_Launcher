package com.dpsmpx.dplauncher

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FolderPanelStorageTest {
    @Test fun workspaceAndBackupRoundTripPreservePanelIdentityAndScroll(){
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val store=WorkspaceStore(ctx)
        val w=Workspace()
        assertTrue(w.reconcile(listOf(CatalogItem("a","A",null))))
        assertTrue(w.createFolder("folder:x","X",Workspace.ROOT))
        assertTrue(w.moveInto("a","folder:x"))
        val grid=GridMetrics(5,8,48,0)
        assertTrue(w.setFolderPanel("folder:x",Orientation.PORTRAIT,GridRectangle(1,2,3),grid))
        assertTrue(w.setFolderPanel("folder:x",Orientation.LANDSCAPE,GridRectangle(1,3,2),grid))
        assertTrue(w.rememberFolderScroll("folder:x",Orientation.PORTRAIT,"a",0,12))
        val restored=store.decodeWorkspace(store.encodeWorkspace(w))
        assertEquals(w.snapshot(),restored.snapshot())
        val backup=BackupDocuments(ctx,store)
        assertEquals(w.snapshot(),backup.decode(backup.encodeSettings(w,emptyMap())).workspace.snapshot())
        val old=org.json.JSONObject(store.encodeWorkspace(w))
        val entries=old.getJSONArray("entries")
        for(i in 0 until entries.length()){
            entries.getJSONObject(i).remove("portraitPanel")
            entries.getJSONObject(i).remove("landscapePanel")
        }
        assertNull(store.decodeWorkspace(old.toString()).get("folder:x")?.portraitPanel)
    }
}
