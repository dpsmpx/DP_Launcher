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
    @Test fun dirtyMarkerReadsOnlyValidStringValues(){
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val name="backup-marker-"+java.util.UUID.randomUUID()
        val p=ctx.getSharedPreferences(name,android.content.Context.MODE_PRIVATE)
        try{
            assertNull(AutoBackup.pendingChange(p))
            assertTrue(p.edit().putInt("pendingChangeToken",7).commit())
            assertNull(AutoBackup.pendingChange(p))
            val marker=AutoBackup.recordChange(p)
            assertEquals(marker,AutoBackup.pendingChange(p))
            assertTrue(p.edit().remove("pendingChangeToken").commit())
            assertNull(AutoBackup.pendingChange(p))
        }finally{ctx.deleteSharedPreferences(name)}
    }
    @Test fun periodicScheduleIsIdempotentAndChangesOnlyWhenRequired(){
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("dpDisposable")=="true")
        assertTrue(android.os.Build.HARDWARE in listOf("ranchu","goldfish")||
            android.os.Build.FINGERPRINT.startsWith("generic"))
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val scheduler=ctx.getSystemService(android.app.job.JobScheduler::class.java)
        val component=android.content.ComponentName(ctx,BackupJob::class.java)
        val old=scheduler.getPendingJob(AutoBackup.PERIODIC)
        val day=86400000L
        try{
            scheduler.cancel(AutoBackup.PERIODIC)
            assertFalse(AutoBackup.syncPeriodic(scheduler,component,null))
            assertTrue(AutoBackup.syncPeriodic(scheduler,component,day))
            val first=requireNotNull(scheduler.getPendingJob(AutoBackup.PERIODIC))
            assertTrue(first.isPersisted);assertTrue(first.isPeriodic)
            assertEquals(day,first.intervalMillis)
            assertEquals(4320000L,first.flexMillis)
            assertFalse(AutoBackup.syncPeriodic(scheduler,component,day))
            assertEquals(first,scheduler.getPendingJob(AutoBackup.PERIODIC))
            assertTrue(AutoBackup.syncPeriodic(scheduler,component,2*day))
            assertEquals(2*day,scheduler.getPendingJob(AutoBackup.PERIODIC)?.intervalMillis)
            assertEquals(8640000L,scheduler.getPendingJob(AutoBackup.PERIODIC)?.flexMillis)
            assertFalse(AutoBackup.syncPeriodic(scheduler,component,2*day))
            assertTrue(AutoBackup.syncPeriodic(scheduler,component,null))
            assertNull(scheduler.getPendingJob(AutoBackup.PERIODIC))
            assertFalse(AutoBackup.syncPeriodic(scheduler,component,null))
        }finally{
            scheduler.cancel(AutoBackup.PERIODIC)
            if(old!=null)assertEquals(android.app.job.JobScheduler.RESULT_SUCCESS,scheduler.schedule(old))
        }
    }
    @Test fun changeScheduleRepairsInvalidJobWithoutResettingValidWindow(){
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("dpDisposable")=="true")
        assertTrue(android.os.Build.HARDWARE in listOf("ranchu","goldfish")||
            android.os.Build.FINGERPRINT.startsWith("generic"))
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val scheduler=ctx.getSystemService(android.app.job.JobScheduler::class.java)
        val component=android.content.ComponentName(ctx,BackupJob::class.java)
        val old=scheduler.getPendingJob(AutoBackup.CHANGE)
        try{
            scheduler.cancel(AutoBackup.CHANGE)
            assertFalse(AutoBackup.syncChange(scheduler,component,false))
            assertEquals(android.app.job.JobScheduler.RESULT_SUCCESS,scheduler.schedule(
                android.app.job.JobInfo.Builder(AutoBackup.CHANGE,component).setMinimumLatency(120000L).build()))
            assertTrue(AutoBackup.syncChange(scheduler,component,true))
            val first=requireNotNull(scheduler.getPendingJob(AutoBackup.CHANGE))
            assertTrue(first.isPersisted)
            assertFalse(first.isPeriodic)
            assertEquals(60000L,first.minLatencyMillis)
            assertFalse(AutoBackup.syncChange(scheduler,component,true))
            assertEquals(first,scheduler.getPendingJob(AutoBackup.CHANGE))
            assertTrue(AutoBackup.syncChange(scheduler,component,false))
            assertNull(scheduler.getPendingJob(AutoBackup.CHANGE))
            assertFalse(AutoBackup.syncChange(scheduler,component,false))
        }finally{
            scheduler.cancel(AutoBackup.CHANGE)
            if(old!=null)assertEquals(android.app.job.JobScheduler.RESULT_SUCCESS,scheduler.schedule(old))
        }
    }
    @Test fun changeDuringBackupRemainsPendingUntilNewSnapshotIsVerified(){
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("dpDisposable")=="true")
        assertTrue(android.os.Build.HARDWARE in listOf("ranchu","goldfish")||
            android.os.Build.FINGERPRINT.startsWith("generic"))
        val base=InstrumentationRegistry.getInstrumentation().targetContext
        val prefix="qa-backup-change-"+UUID.randomUUID()
        val root=java.io.File(base.cacheDir,prefix)
        check(root.mkdirs())
        val ctx=object:android.content.ContextWrapper(base){
            override fun getFilesDir()=root
            override fun getSharedPreferences(name:String,mode:Int)=base.getSharedPreferences("$prefix-$name",mode)
        }
        val p=AutoBackup.config(ctx)
        val ui=ctx.getSharedPreferences("ui",Context.MODE_PRIVATE)
        val store=WorkspaceStore(ctx)
        val docs=BackupDocuments(ctx,store)
        try{
            val w=com.dpsmpx.dplauncher.core.Workspace().apply{check(reconcile(emptyList()))}
            store.save(w)
            check(p.edit().putBoolean("changes",true).putInt("retention",3).commit())
            check(ui.edit().putInt("cellDp",48).commit())
            val first=AutoBackup.recordChange(p)
            var checks=0
            var latest=""
            assertTrue(AutoBackup.run(ctx,AutoBackup.CHANGE){
                // First stop check precedes the snapshot, second follows it.
                if(++checks==2){
                    check(ui.edit().putInt("cellDp",64).commit())
                    latest=AutoBackup.recordChange(p)
                }
                false
            })
            assertNotEquals(first,latest)
            assertEquals(latest,AutoBackup.pendingChange(p))
            assertTrue(AutoBackup.retryChange(p,true))
            val oldCopy=AutoBackup.copies(ctx).single()
            assertEquals(48,docs.decode(AutoBackup.readCopy(ctx,oldCopy)).settings["cellDp"])
            assertTrue(AutoBackup.run(ctx,AutoBackup.CHANGE){false})
            assertNull(AutoBackup.pendingChange(p))
            assertFalse(AutoBackup.retryChange(p,true))
            val nextCopy=AutoBackup.copies(ctx).single{it!=oldCopy}
            assertEquals(64,docs.decode(AutoBackup.readCopy(ctx,nextCopy)).settings["cellDp"])
            val cancelled=AutoBackup.recordChange(p)
            assertFalse(AutoBackup.run(ctx,AutoBackup.CHANGE){true})
            assertEquals(cancelled,AutoBackup.pendingChange(p))
            assertTrue(AutoBackup.retryChange(p,false))
            check(p.edit().putBoolean("changes",false).commit())
            assertFalse(AutoBackup.retryChange(p,false))
            assertEquals(cancelled,AutoBackup.pendingChange(p))
        }finally{
            base.deleteSharedPreferences("$prefix-auto_backup")
            base.deleteSharedPreferences("$prefix-ui")
            check(root.deleteRecursively())
        }
    }
    @Test fun changeScheduleCanReplaceCompletingJobAndRepairLostJob(){
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("dpDisposable")=="true")
        assertTrue(android.os.Build.HARDWARE in listOf("ranchu","goldfish")||
            android.os.Build.FINGERPRINT.startsWith("generic"))
        val base=InstrumentationRegistry.getInstrumentation().targetContext
        val name="qa-schedule-"+UUID.randomUUID()
        val p=base.getSharedPreferences(name,Context.MODE_PRIVATE)
        val ctx=object:android.content.ContextWrapper(base){
            override fun getSharedPreferences(key:String,mode:Int)=
                if(key=="auto_backup")p else super.getSharedPreferences(key,mode)
        }
        val s=base.getSystemService(android.app.job.JobScheduler::class.java)
        val old=s.getPendingJob(AutoBackup.CHANGE)
        // The fresh QA emulator must not have a user's enabled backup policy.
        assertFalse(AutoBackup.config(base).getBoolean("changes",false))
        assertFalse(AutoBackup.config(base).getBoolean("periodic",false))
        try{
            s.cancel(AutoBackup.CHANGE)
            check(p.edit().putBoolean("changes",true).commit())
            AutoBackup.schedule(ctx)
            assertNull(s.getPendingJob(AutoBackup.CHANGE))
            AutoBackup.changed(ctx)
            val token=AutoBackup.pendingChange(p)
            assertNotNull(token)
            val pending=requireNotNull(s.getPendingJob(AutoBackup.CHANGE))
            AutoBackup.schedule(ctx)
            assertEquals(pending,s.getPendingJob(AutoBackup.CHANGE))
            // Simulate the completion callback just before Android removes
            // the old registration. A later change must force replacement.
            // Model a successful acknowledgement using an isolated preference.
            check(p.edit().remove("pendingChangeToken").commit())
            var callbackRetry=true
            AutoBackup.finishChange(p,true){callbackRetry=it}
            assertFalse(callbackRetry)
            AutoBackup.changed(ctx)
            val later=AutoBackup.pendingChange(p)
            assertNotNull(later)
            assertNotEquals(token,later)
            assertNotNull(s.getPendingJob(AutoBackup.CHANGE))
            // A lost registration can be repaired from persisted change intent.
            s.cancel(AutoBackup.CHANGE)
            AutoBackup.schedule(ctx)
            assertNotNull(s.getPendingJob(AutoBackup.CHANGE))
            assertEquals(later,AutoBackup.pendingChange(p))
            check(p.edit().putBoolean("changes",false).commit())
            AutoBackup.schedule(ctx)
            assertNull(s.getPendingJob(AutoBackup.CHANGE))
        }finally{
            s.cancel(AutoBackup.CHANGE)
            if(old!=null)assertEquals(android.app.job.JobScheduler.RESULT_SUCCESS,s.schedule(old))
            base.deleteSharedPreferences(name)
        }
    }
    @Test fun bootReceiverIsPrivateAndOnlyAcceptsBootCompleted(){
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val component=android.content.ComponentName(ctx,BackupBootReceiver::class.java)
        @Suppress("DEPRECATION")
        val info=ctx.packageManager.getReceiverInfo(component,0)
        assertFalse(info.exported)
        assertFalse(info.directBootAware)
        val prefs=AutoBackup.config(ctx)
        val before=prefs.all
        BackupBootReceiver().onReceive(ctx,android.content.Intent("com.dpsmpx.invalid"))
        assertEquals(before,prefs.all)
    }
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
    @Test fun malformedBackupSettingsFailBeforeMutatingPreferences(){
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val docs=BackupDocuments(ctx,WorkspaceStore(ctx))
        val prefsName="dp_qa_backup_settings_"+UUID.randomUUID()
        val prefs=ctx.getSharedPreferences(prefsName,Context.MODE_PRIVATE)
        val raw=docs.encodeSettings(com.dpsmpx.dplauncher.core.Workspace(),emptyMap())
        try{
            check(prefs.edit().putString("private_marker","preserved").putInt("cellDp",48).commit())
            val before=prefs.all
            for(value in listOf("1",1.5,true)){
                val obj=org.json.JSONObject(raw).put("schema",value)
                assertTrue(runCatching{docs.decode(obj.toString())}.isFailure)
            }
            assertTrue(runCatching{docs.decode(org.json.JSONObject(raw).put("settings","invalid").toString())}.isFailure)
            assertTrue(runCatching{docs.decode(org.json.JSONObject(raw).put("settings",org.json.JSONObject().put("aliases",org.json.JSONObject())).toString())}.isFailure)
            assertTrue(runCatching{docs.decode(org.json.JSONObject(raw).put("settings",org.json.JSONObject().put("webSearchEngine","invalid")).toString())}.isFailure)
            assertTrue(runCatching{docs.decode(org.json.JSONObject(raw).put("settings",org.json.JSONObject().put("searchOrder","invalid")).toString())}.isFailure)
            assertTrue(runCatching{docs.applySettings(prefs,mapOf("private_marker" to "overwritten"))}.isFailure)
            assertTrue(runCatching{docs.applySettings(prefs,mapOf("cellDp" to 999))}.isFailure)
            assertEquals(before,prefs.all)
            assertTrue(docs.applySettings(prefs,mapOf("cellDp" to 52)))
            assertEquals("preserved",prefs.getString("private_marker",null))
            assertEquals(52,prefs.getInt("cellDp",0))
        }finally{ctx.deleteSharedPreferences(prefsName)}
    }
    @Test fun portableSettingsAndChangeTrackingShareOnePolicy(){
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val docs=BackupDocuments(ctx,WorkspaceStore(ctx))
        val values=mapOf<String,Any>("cellDp" to 64,"dockEnabled" to true,
            "dpWallpaperVideoTint" to 25,"dpWallpaperDsl" to com.dpsmpx.dplauncher.core.WallpaperDsl.MATRIX_DATA_EXAMPLE,
            "webSearchEngine" to "BRAVE","searchOrder" to "CONTACT_WEB_LOCAL","history" to "private","dpWallpaperLibraryScriptId" to "local","dpWallpaperVideo" to "local")
        val decoded=docs.decode(docs.encodeSettings(com.dpsmpx.dplauncher.core.Workspace(),values))
        assertEquals(values.filterKeys{BackupDocuments.isPortableSetting(it)},decoded.settings)
        assertFalse(BackupDocuments.isPortableSetting(null))
        assertFalse(BackupDocuments.isPortableSetting("contacts"))
    }
    @Test fun portableBackupCannotInjectLocalScriptIdentity(){
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val docs=BackupDocuments(ctx,WorkspaceStore(ctx))
        val name="dp_qa_restore_identity_"+UUID.randomUUID()
        val prefs=ctx.getSharedPreferences(name,Context.MODE_PRIVATE)
        val old=com.dpsmpx.dplauncher.core.WallpaperDsl.EXAMPLE
        val next=com.dpsmpx.dplauncher.core.WallpaperDsl.MATRIX_DATA_EXAMPLE
        val id="a".repeat(32)
        try{
            check(prefs.edit().putString("dpWallpaperDsl",old).putString(WallpaperLibrary.ACTIVE_SCRIPT,id).commit())
            val raw=docs.encode(com.dpsmpx.dplauncher.core.Workspace(),prefs)
            assertFalse(raw.contains(WallpaperLibrary.ACTIVE_SCRIPT))
            val forged=org.json.JSONObject(raw)
            forged.getJSONObject("settings").put(WallpaperLibrary.ACTIVE_SCRIPT,"b".repeat(32))
            forged.put("localUndoWallpaperScriptId","b".repeat(32))
            val decoded=docs.decode(forged.toString())
            assertFalse(decoded.settings.containsKey(WallpaperLibrary.ACTIVE_SCRIPT))
            assertTrue(docs.applySettings(prefs,decoded.settings))
            assertEquals(id,prefs.getString(WallpaperLibrary.ACTIVE_SCRIPT,null))
            assertTrue(docs.applySettings(prefs,mapOf("dpWallpaperDsl" to next)))
            assertFalse(prefs.contains(WallpaperLibrary.ACTIVE_SCRIPT))
            assertTrue(docs.applySettingsWithIdentity(prefs,mapOf("dpWallpaperDsl" to old),true,id))
            assertEquals(id,prefs.getString(WallpaperLibrary.ACTIVE_SCRIPT,null))
            val before=prefs.all
            assertTrue(runCatching{docs.applySettingsWithIdentity(prefs,mapOf("dpWallpaperDsl" to old),true,"bad")}.isFailure)
            assertEquals(before,prefs.all)
            assertTrue(docs.applySettings(prefs,emptyMap()))
            assertFalse(prefs.contains(WallpaperLibrary.ACTIVE_SCRIPT))
        }finally{ctx.deleteSharedPreferences(name)}
    }
    @Test fun backupUtf8RejectsDamagedBytesInsteadOfChangingUserText(){
        val text="Русский English \uD83D\uDE80"
        assertEquals(text,BackupDocuments.decodeUtf8(text.toByteArray(Charsets.UTF_8)))
        assertEquals("\uFFFD",BackupDocuments.decodeUtf8("\uFFFD".toByteArray(Charsets.UTF_8)))
        for(bytes in listOf(byteArrayOf(0xc3.toByte(),0x28),byteArrayOf(0xe2.toByte(),0x82.toByte()),
            byteArrayOf(0xc0.toByte(),0xaf.toByte()),byteArrayOf(0xed.toByte(),0xa0.toByte(),0x80.toByte()))){
            assertTrue(runCatching{BackupDocuments.decodeUtf8(bytes)}.isFailure)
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
