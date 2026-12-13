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
    @Test fun boundedAtomicStorageAndAbortedWritePreserveCommittedData(){
        val base=InstrumentationRegistry.getInstrumentation().targetContext
        val temp=File(base.cacheDir,"qa-bounded-"+java.util.UUID.randomUUID()).apply{mkdirs()}
        try{
            val file=android.util.AtomicFile(File(temp,"data"))
            val original="old".toByteArray()
            PrivateStorage.write(file,original,8)
            assertArrayEquals(original,PrivateStorage.read(file,8))
            assertTrue(runCatching{PrivateStorage.write(file,ByteArray(9),8)}.isFailure)
            assertTrue(runCatching{PrivateStorage.write(file,"new".toByteArray(),8){error("cancel before commit")}}.isFailure)
            assertArrayEquals(original,PrivateStorage.read(file,8))
            assertTrue(runCatching{PrivateStorage.read(file,2)}.isFailure)
            assertArrayEquals(original,PrivateStorage.read(file,8))
        }finally{temp.deleteRecursively()}
    }
    @Test fun streamingVerificationChecksEveryByteAndExactEof(){
        val expected=ByteArray(20000){(it%251).toByte()}
        assertTrue(PrivateStorage.matches(expected.inputStream(),expected))
        for(index in listOf(0,8191,8192,expected.lastIndex)){
            val corrupt=expected.copyOf();corrupt[index]=(corrupt[index].toInt() xor 1).toByte()
            assertFalse(PrivateStorage.matches(corrupt.inputStream(),expected))
        }
        assertFalse(PrivateStorage.matches(expected.copyOf(expected.size-1).inputStream(),expected))
        assertFalse(PrivateStorage.matches((expected+byteArrayOf(0)).inputStream(),expected))
        assertTrue(PrivateStorage.matches(byteArrayOf().inputStream(),byteArrayOf()))
        val fragmented=object:java.io.ByteArrayInputStream(expected){
            override fun read(b:ByteArray,off:Int,len:Int)=super.read(b,off,minOf(len,7))
        }
        assertTrue(PrivateStorage.matches(fragmented,expected))
    }
    @Test fun exactPrivateReadHandlesLimitsEmptyAndAtomicRecovery(){
        val base=InstrumentationRegistry.getInstrumentation().targetContext
        val temp=File(base.cacheDir,"qa-exact-"+java.util.UUID.randomUUID()).apply{mkdirs()}
        try{
            val target=File(temp,"data")
            val file=android.util.AtomicFile(target)
            val data=ByteArray(32769){(it%127).toByte()}
            PrivateStorage.write(file,data,data.size)
            assertArrayEquals(data,PrivateStorage.read(file,data.size))
            assertTrue(runCatching{PrivateStorage.read(file,data.size-1)}.isFailure)
            File(temp,"data.bak").writeBytes(data)
            target.writeText("interrupted")
            assertArrayEquals(data,PrivateStorage.read(file,data.size))
            target.writeBytes(byteArrayOf())
            assertArrayEquals(byteArrayOf(),PrivateStorage.read(file,1))
        }finally{temp.deleteRecursively()}
    }
    @Test fun oversizedWorkspaceAndCorruptJournalFailClosed(){
        val base=InstrumentationRegistry.getInstrumentation().targetContext
        val id="qa-corrupt-"+java.util.UUID.randomUUID()
        val temp=File(base.cacheDir,id).apply{mkdirs()}
        val ctx=object:ContextWrapper(base){override fun getFilesDir()=temp}
        val prefs=base.getSharedPreferences(id,Context.MODE_PRIVATE)
        try{
            val store=WorkspaceStore(ctx)
            val documents=BackupDocuments(ctx,store)
            val journal=RestoreJournal(ctx,store,documents)
            val old=Workspace()
            assertTrue(old.reconcile(listOf(CatalogItem("app:old","Old",null))))
            assertTrue(prefs.edit().putInt("cellDp",48).commit())
            store.save(old)
            val pending=File(temp,"restore-pending.json")
            pending.writeText("broken journal")
            assertTrue(journal.hasPending())
            assertTrue(runCatching{journal.recover(prefs)}.isFailure)
            assertTrue(runCatching{journal.replace(old,Workspace(),emptyMap(),prefs)}.isFailure)
            assertEquals("broken journal",pending.readText())
            assertEquals(old.snapshot(),store.load().snapshot())
            assertEquals(48,prefs.getInt("cellDp",0))
            assertFalse(File(temp,"before-import.json").exists())
            val workspace=File(temp,"workspace.json")
            java.io.RandomAccessFile(workspace,"rw").use{it.setLength(WorkspaceStore.MAX_BYTES.toLong()+1)}
            assertTrue(runCatching{store.load()}.isFailure)
            assertEquals(WorkspaceStore.MAX_BYTES.toLong()+1,workspace.length())
        }finally{base.deleteSharedPreferences(id);temp.deleteRecursively()}
    }
    @Test fun damagedUtf8JournalAndWorkspaceFailClosed(){
        val base=InstrumentationRegistry.getInstrumentation().targetContext
        val id="qa-utf8-restore-"+java.util.UUID.randomUUID()
        val temp=File(base.cacheDir,id).apply{mkdirs()}
        val ctx=object:ContextWrapper(base){override fun getFilesDir()=temp}
        val prefs=base.getSharedPreferences(id,Context.MODE_PRIVATE)
        try{
            val store=WorkspaceStore(ctx);val documents=BackupDocuments(ctx,store)
            val old=Workspace();assertTrue(old.reconcile(listOf(CatalogItem("app:old","Old",null))))
            val next=Workspace();assertTrue(next.reconcile(listOf(CatalogItem("app:new","New",null))))
            store.save(next);check(prefs.edit().putInt("cellDp",72).commit())
            // Invalid UTF-8 within an otherwise valid JSON string used to become U+FFFD.
            val raw=documents.encodeSettings(old,mapOf("cellDp" to 48)).replace("Old","BAD_UTF8")
            check(raw.contains("BAD_UTF8"))
            fun damaged(text:String)=text.substringBefore("BAD_UTF8").toByteArray()+byteArrayOf(0xc3.toByte(),0x28)+
                text.substringAfter("BAD_UTF8").toByteArray()
            val pending=File(temp,"restore-pending.json")
            val bad=damaged(raw);pending.writeBytes(bad)
            val journal=RestoreJournal(ctx,store,documents)
            assertTrue(runCatching{journal.recover(prefs)}.isFailure)
            assertArrayEquals(bad,pending.readBytes())
            assertEquals(next.snapshot(),store.load().snapshot())
            assertEquals(72,prefs.getInt("cellDp",0))
            val workspace=File(temp,"workspace.json")
            val corrupt=damaged(store.encodeWorkspace(old).replace("Old","BAD_UTF8"))
            workspace.writeBytes(corrupt)
            assertTrue(runCatching{store.load()}.isFailure)
            assertArrayEquals(corrupt,workspace.readBytes())
        }finally{base.deleteSharedPreferences(id);temp.deleteRecursively()}
    }
    @Test fun unsupportedImportSettingsNeverCreateUndoOrModifyStores(){
        val base=InstrumentationRegistry.getInstrumentation().targetContext
        val id="qa-invalid-import-"+java.util.UUID.randomUUID()
        val temp=File(base.cacheDir,id).apply{mkdirs()}
        val ctx=object:ContextWrapper(base){override fun getFilesDir()=temp}
        val prefs=base.getSharedPreferences(id,Context.MODE_PRIVATE)
        try{
            val store=WorkspaceStore(ctx);val docs=BackupDocuments(ctx,store)
            val old=Workspace();assertTrue(old.reconcile(listOf(CatalogItem("app:old","Old",null))))
            val next=Workspace();assertTrue(next.reconcile(listOf(CatalogItem("app:new","New",null))))
            store.save(old);check(prefs.edit().putInt("cellDp",48).commit())
            val journal=RestoreJournal(ctx,store,docs)
            for(values in listOf(mapOf("private_marker" to "bad"),mapOf("cellDp" to "72"),mapOf("cellDp" to 999))){
                assertTrue(runCatching{journal.replace(old,next,values,prefs)}.isFailure)
                assertFalse(journal.hasPending());assertFalse(File(temp,"before-import.json").exists())
                assertEquals(old.snapshot(),store.load().snapshot());assertEquals(48,prefs.getInt("cellDp",0))
            }
        }finally{base.deleteSharedPreferences(id);temp.deleteRecursively()}
    }
    @Test fun settingsCommitWithoutActualWriteCannotAcknowledgeImport(){
        val base=InstrumentationRegistry.getInstrumentation().targetContext
        val id="qa-false-commit-"+java.util.UUID.randomUUID()
        val temp=File(base.cacheDir,id).apply{mkdirs()}
        val ctx=object:ContextWrapper(base){override fun getFilesDir()=temp}
        val prefs=base.getSharedPreferences(id,Context.MODE_PRIVATE)
        try{
            val store=WorkspaceStore(ctx);val docs=BackupDocuments(ctx,store)
            val old=Workspace();assertTrue(old.reconcile(listOf(CatalogItem("app:old","Old",null))))
            val next=Workspace();assertTrue(next.reconcile(listOf(CatalogItem("app:new","New",null))))
            store.save(old);check(prefs.edit().putInt("cellDp",48).putString("history","private").commit())
            val intercepted=object:android.content.SharedPreferences by prefs{
                override fun edit():android.content.SharedPreferences.Editor{
                    val delegate=prefs.edit()
                    return object:android.content.SharedPreferences.Editor by delegate{
                        override fun commit()=true
                    }
                }
            }
            val journal=RestoreJournal(ctx,store,docs)
            assertTrue(runCatching{journal.replace(old,next,mapOf("cellDp" to 72),intercepted)}.isFailure)
            assertEquals(old.snapshot(),store.load().snapshot())
            assertEquals(48,prefs.getInt("cellDp",0));assertEquals("private",prefs.getString("history",null))
            assertFalse(journal.hasPending())
            assertEquals(old.snapshot(),docs.decode(docs.recoveryText()).workspace.snapshot())
        }finally{base.deleteSharedPreferences(id);temp.deleteRecursively()}
    }
    @Test fun verifiedImportCommitKeepsRecoverySnapshotAndPrivatePreferences(){
        val base=InstrumentationRegistry.getInstrumentation().targetContext
        val id="qa-commit-"+java.util.UUID.randomUUID()
        val temp=File(base.cacheDir,id).apply{mkdirs()}
        val ctx=object:ContextWrapper(base){override fun getFilesDir()=temp}
        val prefs=base.getSharedPreferences(id,Context.MODE_PRIVATE)
        try{
            val store=WorkspaceStore(ctx);val documents=BackupDocuments(ctx,store)
            val old=Workspace();assertTrue(old.reconcile(listOf(CatalogItem("app:old","Old",null))))
            val next=Workspace();assertTrue(next.reconcile(listOf(CatalogItem("app:new","New",null))))
            store.save(old)
            assertTrue(prefs.edit().putInt("cellDp",48).putString("history","private history").commit())
            val journal=RestoreJournal(ctx,store,documents)
            journal.replace(old,next,mapOf("cellDp" to 72),prefs)
            assertEquals(next.snapshot(),store.load().snapshot())
            assertEquals(72,prefs.getInt("cellDp",0))
            assertEquals("private history",prefs.getString("history",null))
            assertFalse(journal.hasPending())
            val recovery=documents.decode(documents.recoveryText())
            assertEquals(old.snapshot(),recovery.workspace.snapshot())
            assertEquals(48,recovery.settings["cellDp"])
            assertFalse(recovery.settings.containsKey("history"))
            assertFalse(journal.recover(prefs))
        }finally{base.deleteSharedPreferences(id);temp.deleteRecursively()}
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
