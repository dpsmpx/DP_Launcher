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
}
