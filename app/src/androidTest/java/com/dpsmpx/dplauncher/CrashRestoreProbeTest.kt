// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.os.Build
import android.os.Process
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.CatalogItem
import com.dpsmpx.dplauncher.core.Workspace
import java.io.File
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Explicit two-process probe. The host kills the prepare process at the real preference commit. */
@RunWith(AndroidJUnit4::class)
class CrashRestoreProbeTest {
    @Test fun interruptedImport(){
        val inst=InstrumentationRegistry.getInstrumentation()
        val args=InstrumentationRegistry.getArguments()
        val phase=args.getString("dpCrashPhase").orEmpty()
        assumeTrue("Only invoked by crash-restore-qa.sh",phase.isNotEmpty())
        assertEquals("true",args.getString("dpDisposable"))
        assertTrue(Build.HARDWARE.contains("ranchu")||Build.HARDWARE.contains("goldfish")||Build.FINGERPRINT.startsWith("generic"))
        val stage=args.getString("dpCrashStage").orEmpty()
        require(stage in setOf("before-prefs","after-prefs"))
        val base=inst.targetContext
        val fixture=File(base.cacheDir,"dp-qa-crash-restore")
        val prefsName="dp-qa-crash-restore"
        val marker=File(fixture,"ready")
        val ctx=object:ContextWrapper(base){override fun getFilesDir()=fixture}
        if(phase=="prepare"){
            check(!fixture.exists()||fixture.deleteRecursively())
            check(fixture.mkdirs())
            base.deleteSharedPreferences(prefsName)
        }
        val prefs=base.getSharedPreferences(prefsName,Context.MODE_PRIVATE)
        val store=WorkspaceStore(ctx)
        val docs=BackupDocuments(ctx,store)
        val journal=RestoreJournal(ctx,store,docs)
        fun workspace(id:String)=Workspace().apply{
            check(reconcile(listOf(CatalogItem("app:"+id,id,null))))
        }
        val old=workspace("old")
        val next=workspace("new")
        val oldSource=com.dpsmpx.dplauncher.core.WallpaperDsl.EXAMPLE
        val newSource=com.dpsmpx.dplauncher.core.WallpaperDsl.MATRIX_DATA_EXAMPLE
        val activeId="a".repeat(32)
        if(phase=="prepare"){
            store.save(old)
            check(prefs.edit().putInt("cellDp",48).putString("history","private")
                .putString("dpWallpaperDsl",oldSource).putString(WallpaperLibrary.ACTIVE_SCRIPT,activeId).commit())
            val intercepted=object:SharedPreferences by prefs{
                override fun edit():SharedPreferences.Editor{
                    val delegate=prefs.edit()
                    return object:SharedPreferences.Editor by delegate{
                        override fun commit():Boolean{
                            if(stage=="after-prefs")check(delegate.commit())
                            check(journal.hasPending())
                            check(store.load().snapshot()==next.snapshot())
                            PrivateStorage.write(android.util.AtomicFile(marker),("$stage "+Process.myPid()).toByteArray(),128)
                            // No rollback/finally in this process: host force-stops it.
                            Thread.sleep(120000)
                            error("Host did not terminate prepare process")
                        }
                    }
                }
            }
            journal.replace(old,next,mapOf("cellDp" to 72,"dpWallpaperDsl" to newSource),intercepted)
            error("Prepare process unexpectedly committed")
        }
        require(phase=="verify")
        assertTrue(marker.readText().startsWith("$stage "))
        assertTrue(journal.hasPending())
        assertEquals(next.snapshot(),store.load().snapshot())
        assertEquals(if(stage=="after-prefs")72 else 48,prefs.getInt("cellDp",0))
        assertEquals(if(stage=="after-prefs")newSource else oldSource,prefs.getString("dpWallpaperDsl",null))
        assertEquals(if(stage=="after-prefs")null else activeId,prefs.getString(WallpaperLibrary.ACTIVE_SCRIPT,null))
        assertTrue(journal.recover(prefs))
        assertEquals(old.snapshot(),store.load().snapshot())
        assertEquals(48,prefs.getInt("cellDp",0))
        assertEquals("private",prefs.getString("history",null))
        assertEquals(oldSource,prefs.getString("dpWallpaperDsl",null))
        assertEquals(activeId,prefs.getString(WallpaperLibrary.ACTIVE_SCRIPT,null))
        assertFalse(docs.recoveryText().contains(activeId))
        assertFalse(journal.hasPending())
        assertFalse(journal.recover(prefs))
        assertEquals(old.snapshot(),docs.decode(docs.recoveryText()).workspace.snapshot())
        assertTrue(base.deleteSharedPreferences(prefsName))
        assertTrue(fixture.deleteRecursively())
    }
}
