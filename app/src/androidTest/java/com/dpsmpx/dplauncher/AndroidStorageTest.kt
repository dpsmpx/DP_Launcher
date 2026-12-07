// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.content.ContextWrapper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.*
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AndroidStorageTest{
    @Test fun atomicStoreRoundTrip(){
        val base=InstrumentationRegistry.getInstrumentation().targetContext
        val temp=File(base.cacheDir,"qa-"+java.util.UUID.randomUUID()).apply{mkdirs()}
        val ctx=object:ContextWrapper(base){override fun getFilesDir()=temp}
        try{
            val store=WorkspaceStore(ctx)
            val w=Workspace()
            assertTrue(w.reconcile(listOf(CatalogItem("app:test","Тест",null))))
            assertTrue(w.createWeb("Example","https://example.com"))
            w.locked=true
            store.save(w)
            val actual=store.load()
            assertEquals(w.snapshot(),actual.snapshot());assertTrue(actual.locked)
            File(temp,"workspace.json").writeText("broken")
            assertTrue(runCatching{store.load()}.isFailure)
            assertEquals("broken",File(temp,"workspace.json").readText())
        }finally{temp.deleteRecursively()}
    }
    @Test fun iconPackPortableSettingRoundTrip(){
        val base=InstrumentationRegistry.getInstrumentation().targetContext
        val name="qa-iconpack-"+java.util.UUID.randomUUID()
        val prefs=base.getSharedPreferences(name,Context.MODE_PRIVATE)
        val documents=BackupDocuments(base,WorkspaceStore(base))
        val workspace=Workspace()
        try{
            assertTrue(prefs.edit().putString("iconPack","com.example.icons").commit())
            val encoded=documents.encode(workspace,prefs)
            val decoded=documents.decode(encoded)
            assertEquals("com.example.icons",decoded.settings["iconPack"])
            assertTrue(documents.applySettings(prefs,emptyMap()))
            assertFalse(prefs.contains("iconPack"))
            assertTrue(documents.applySettings(prefs,decoded.settings))
            assertEquals("com.example.icons",prefs.getString("iconPack",""))
            assertTrue(runCatching{documents.decode(documents.encodeSettings(workspace,mapOf("iconPack" to "../bad")))}.isFailure)
            assertEquals("com.example.icons",prefs.getString("iconPack",""))
        }finally{base.deleteSharedPreferences(name)}
    }
    @Test fun androidInventoryJsonRoundTrip(){
        val entries=listOf(InventoryItem("com.test","Тест, \"Example\"","com.store","Store"))
        assertEquals(entries,InventoryCodec.decode(InventoryCodec.encode(entries,InventoryFormat.JSON)))
    }
    @Test fun androidCryptoRoundTrip(){
        val password="QA only".toCharArray()
        val material=BackupCrypto.newMaterial(password)
        try{val raw=BackupCrypto.encrypt("Тест",material);assertEquals("Тест",BackupCrypto.decrypt(raw,password))}
        finally{material.key.fill(0);password.fill(0.toChar())}
    }
    @Test fun recoverPersistedInterruptedImport(){
        val base=InstrumentationRegistry.getInstrumentation().targetContext
        val id="qa-journal-"+java.util.UUID.randomUUID()
        val temp=File(base.cacheDir,id).apply{mkdirs()}
        val ctx=object:ContextWrapper(base){override fun getFilesDir()=temp}
        val prefs=base.getSharedPreferences(id,Context.MODE_PRIVATE)
        try{
            val store=WorkspaceStore(ctx);val documents=BackupDocuments(ctx,store)
            val old=Workspace();assertTrue(old.reconcile(listOf(CatalogItem("app:old","Old",null))))
            assertTrue(prefs.edit().putInt("cellDp",48).commit())
            store.save(old)
            val journal=android.util.AtomicFile(File(temp,"restore-pending.json"))
            val output=journal.startWrite()
            try{output.write(documents.encode(old,prefs).toByteArray(Charsets.UTF_8));journal.finishWrite(output)}
            catch(e:Exception){journal.failWrite(output);throw e}
            // Model a process interrupted after one store was replaced.
            val next=Workspace();assertTrue(next.reconcile(listOf(CatalogItem("app:new","New",null))))
            store.save(next)
            assertTrue(prefs.edit().putInt("cellDp",72).commit())
            val freshStore=WorkspaceStore(ctx)
            val recovery=RestoreJournal(ctx,freshStore,BackupDocuments(ctx,freshStore))
            assertTrue(recovery.hasPending());assertTrue(recovery.recover(prefs))
            assertEquals(old.snapshot(),freshStore.load().snapshot())
            assertEquals(48,prefs.getInt("cellDp",0));assertFalse(recovery.hasPending())
            assertFalse(recovery.recover(prefs))
        }finally{
            base.deleteSharedPreferences(id);temp.deleteRecursively()
        }
    }
}
