// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.LinearLayout
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OpenFolderPresentationTest{
    @Test fun panelHasRealHalfHeightAndCorrectOffset(){
        val inst=InstrumentationRegistry.getInstrumentation()
        inst.runOnMainSync{
            for(position in FolderOpenPosition.entries){
                val root=LinearLayout(inst.targetContext).apply{orientation=LinearLayout.VERTICAL}
                var opened=0
                val panel=OpenFolderPresentation.attach(root,position,FolderOpenStyle.DEFAULT,-1){opened++}
                root.measure(View.MeasureSpec.makeMeasureSpec(320,View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(400,View.MeasureSpec.EXACTLY))
                root.layout(0,0,320,400)
                assertEquals(position.before*100,panel.top)
                assertEquals(position.body*100,panel.height)
                assertEquals(320,panel.width)
                assertTrue(panel.background is GradientDrawable)
                assertTrue(panel.performLongClick());assertEquals(1,opened)
            }
        }
    }
    @Test fun appearanceAndPositionSurviveWorkspaceAndPortableBackup(){
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val store=WorkspaceStore(ctx)
        val w=Workspace()
        assertTrue(w.createFolder("folder:x","X",Workspace.ROOT))
        val style=FolderOpenStyle(0xff88aacc.toInt(),31,false)
        assertTrue(w.setFolderOpenStyle("folder:x",style))
        assertEquals(style,store.decodeWorkspace(store.encodeWorkspace(w)).get("folder:x")?.openStyle)
        val docs=BackupDocuments(ctx,store)
        val decoded=docs.decode(docs.encodeSettings(w,mapOf("folderOpenPosition" to "CENTER")))
        assertEquals(style,decoded.workspace.get("folder:x")?.openStyle)
        assertEquals("CENTER",decoded.settings["folderOpenPosition"])
        assertNull(decoded.workspace.get(Workspace.NEW)?.openStyle)
        val legacy=org.json.JSONObject(store.encodeWorkspace(w))
        val entries=legacy.getJSONArray("entries")
        for(i in 0 until entries.length())entries.getJSONObject(i).remove("openStyle")
        assertNull(store.decodeWorkspace(legacy.toString()).get("folder:x")?.openStyle)
    }
    @Test fun invalidFolderPositionCannotMutatePortableSettings(){
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val docs=BackupDocuments(ctx,WorkspaceStore(ctx))
        val prefs=ctx.getSharedPreferences("qa-open-folder-position-"+java.util.UUID.randomUUID(),0)
        try{
            assertTrue(prefs.edit().putString("folderOpenPosition","TOP").commit())
            val before=prefs.all
            try{
                docs.applySettings(prefs,mapOf("folderOpenPosition" to "UNKNOWN"))
                fail("Invalid folder position accepted")
            }catch(_:IllegalArgumentException){}
            assertEquals(before,prefs.all)
            assertTrue(docs.applySettings(prefs,mapOf("folderOpenPosition" to "CENTER")))
            assertEquals("CENTER",prefs.getString("folderOpenPosition",null))
            assertTrue(docs.applySettings(prefs,emptyMap()))
            assertFalse(prefs.contains("folderOpenPosition"))
        }finally{
            prefs.edit().clear().commit()
        }
    }
    @Test fun malformedFolderAppearanceIsRejectedBeforeRestore(){
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val store=WorkspaceStore(ctx)
        val w=Workspace()
        assertTrue(w.createFolder("folder:x","X",Workspace.ROOT))
        val raw=org.json.JSONObject(store.encodeWorkspace(w))
        val entries=raw.getJSONArray("entries")
        val folder=(0 until entries.length()).map{entries.getJSONObject(it)}.single{it.getString("id")=="folder:x"}
        folder.put("openStyle",org.json.JSONObject().put("color",0xff112233.toInt()).put("opacity",101).put("outline",true))
        try{
            store.decodeWorkspace(raw.toString())
            fail("Invalid opacity accepted")
        }catch(_:IllegalArgumentException){}
    }
    @Test fun emptyMenuActionsAreOnlyForUnlockedOpenFolders(){
        val unlocked=WorkspaceMenuAction.available(false,false,false,true)
        assertTrue(WorkspaceMenuAction.OPEN_STYLE in unlocked)
        assertTrue(WorkspaceMenuAction.COMPACT in unlocked)
        for(actions in listOf(WorkspaceMenuAction.available(false,true,true,true),
            WorkspaceMenuAction.available(true,false,true,true),
            WorkspaceMenuAction.available(false,false,false))){
            assertFalse(WorkspaceMenuAction.OPEN_STYLE in actions)
            assertFalse(WorkspaceMenuAction.COMPACT in actions)
        }
    }
}
