// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.BackupCrypto
import java.security.KeyStore
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AndroidBackupIntegrationTest{
    @Test fun keystoreRoundTripAndMissingKeyFailsClosed(){
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val alias="dp_qa_"+UUID.randomUUID()
        val prefsName=alias
        val password="QA first password".toCharArray()
        val next="QA second password".toCharArray()
        val ks=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
        try{
            val key=BackupKey(ctx,alias,prefsName)
            assertTrue(runCatching{key.encrypt("test")}.isFailure)
            key.configure(password)
            val first=BackupKey(ctx,alias,prefsName).encrypt("first")
            assertEquals("first",BackupCrypto.decrypt(first,password))
            key.configure(next)
            val second=BackupKey(ctx,alias,prefsName).encrypt("second")
            assertEquals("second",BackupCrypto.decrypt(second,next))
            assertEquals("first",BackupCrypto.decrypt(first,password))
            assertTrue(runCatching{BackupCrypto.decrypt(second,password)}.isFailure)
            ks.deleteEntry(alias)
            assertTrue(runCatching{BackupKey(ctx,alias,prefsName).encrypt("must not fall back")}.isFailure)
        }finally{
            ks.deleteEntry(alias);ctx.deleteSharedPreferences(prefsName)
            password.fill(0.toChar());next.fill(0.toChar())
        }
    }
    @Test fun safWithoutPersistedGrantFailsClosed(){
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val tree=Uri.parse("content://com.dpsmpx.invalid.qa/tree/no-permission")
        assertTrue(runCatching{SafBackupTarget(ctx,tree).write("test",false,2){false}}.isFailure)
    }
    @Test fun externalBrowseWithoutGrantFailsClosed(){
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val target=SafBackupTarget(ctx,Uri.parse("content://com.dpsmpx.invalid.qa/tree/no-permission"))
        assertTrue(runCatching{target.copies()}.isFailure)
        assertTrue(runCatching{target.read(SafBackupTarget.Copy("other","other.json"))}.isFailure)
    }
}
