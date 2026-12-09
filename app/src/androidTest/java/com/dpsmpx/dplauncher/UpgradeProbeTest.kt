// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.*
import java.io.File
import java.security.KeyStore
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Real package replacement on the disposable CI emulator; never selected in normal tests. */
@RunWith(AndroidJUnit4::class)
class UpgradeProbeTest {
    @Test fun signedReplacementPreservesData(){
        val args=InstrumentationRegistry.getArguments()
        val phase=args.getString("dpUpgradePhase").orEmpty()
        assumeTrue("Only invoked by upgrade-qa.sh",phase.isNotEmpty())
        assertEquals("true",args.getString("dpDisposable"))
        assertTrue(Build.HARDWARE.contains("ranchu")||Build.HARDWARE.contains("goldfish")||Build.FINGERPRINT.startsWith("generic"))
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val oldCode=args.getString("dpUpgradeOldCode")!!.toLong()
        val nextCode=args.getString("dpUpgradeNewCode")!!.toLong()
        val version=args.getString("dpUpgradeVersion")!!
        val digest=args.getString("dpUpgradeDigest")!!
        val size=args.getString("dpUpgradeSize")!!.toLong()
        val installed=ctx.packageManager.getPackageInfo(ctx.packageName,PlatformPackage.signingFlags())
        val tag="v$version"
        val candidate=ReleaseUpdates.Candidate(tag,version,nextCode,size,digest,
            "https://github.com/${UpdatePolicy.REPO}/releases/download/$tag/${UpdatePolicy.APK}",false)
        val updates=ReleaseUpdates(ctx)
        val store=WorkspaceStore(ctx)
        val ui=ctx.getSharedPreferences("ui",Context.MODE_PRIVATE)
        val docs=BackupDocuments(ctx,store)
        val auto=AutoBackup.config(ctx)
        val scheduler=ctx.getSystemService(android.app.job.JobScheduler::class.java)
        // These bindings are device-local and deliberately absent from portable backups.
        val localWallpaperKeys=listOf(WallpaperLibrary.ACTIVE_SCRIPT,VideoWallpaperStore.KEY,GifWallpaperStore.KEY)
        val fixture=File(ctx.filesDir,"dp-qa-upgrade-fixture")
        val keyName="dp_qa_upgrade_key"
        val keyPrefs="dp-qa-upgrade-key"
        val key=BackupKey(ctx,keyName,keyPrefs)
        val password="QA upgrade password".toCharArray()
        val folder="folder:qa-upgrade"
        val app="app:qa-upgrade"
        val link="https://example.com/upgrade"
        fun workspace()=Workspace().apply{
            check(reconcile(listOf(CatalogItem(app,"Upgrade fixture",null))))
            check(createFolder(folder,"QA upgrade",Workspace.ROOT))
            check(moveInto(app,folder))
            check(createWeb("Upgrade link",link,folder))
            check(setFolderModes(folder,3))
            includeHidden=true
            collision=Collision.SHIFT
            locked=true
        }
        // A cached APK must be verifiable without any release-server request.
        // Fail the process on network IO from the instrumentation thread.
        val previousPolicy=android.os.StrictMode.getThreadPolicy()
        android.os.StrictMode.setThreadPolicy(android.os.StrictMode.ThreadPolicy.Builder(previousPolicy)
            .detectNetwork().penaltyDeathOnNetwork().build())
        try{
            when(phase){
                "prepare"->{
                    assertEquals(oldCode,PlatformPackage.versionCode(installed))
                    assertTrue(nextCode>oldCode)
                    val apk=updates.verified(candidate)
                    assertEquals(UpdatePolicy.fileName(digest),apk.name)
                    val uri=UpdateProvider.uri(ctx,digest)
                    assertTrue(ctx.contentResolver.openInputStream(uri)!!.use{UpdatePolicy.matches(it,size,digest)})
                    assertTrue(runCatching{updates.verified(candidate.copy(size=size+1))}.isFailure)
                    assertTrue(runCatching{updates.verified(candidate.copy(code=oldCode))}.isFailure)
                    // Same exact length, but changed bytes, must fail before archive inspection.
                    java.io.RandomAccessFile(apk,"rw").use{file->
                        val first=file.readByte()
                        try{
                            file.seek(0);file.writeByte(first.toInt() xor 1)
                            assertTrue(runCatching{updates.verified(candidate)}.isFailure)
                        }finally{file.seek(0);file.writeByte(first.toInt());file.fd.sync()}
                    }
                    assertEquals(apk,updates.verified(candidate))
                    check(!fixture.exists()||fixture.deleteRecursively())
                    check(fixture.mkdirs())
                    PrivateStorage.write(android.util.AtomicFile(File(fixture,"previous.json")),
                        docs.encode(store.load(),ui).toByteArray(),BackupDocuments.MAX_BYTES)
                    val localWallpaper=org.json.JSONObject()
                    for(k in localWallpaperKeys)ui.getString(k,null)?.let{localWallpaper.put(k,it)}
                    PrivateStorage.write(android.util.AtomicFile(File(fixture,"wallpaper-local.json")),
                        localWallpaper.toString().toByteArray(),8192)
                    store.save(workspace())
                    check(ui.edit().putInt("cellDp",52).putBoolean("dockEnabled",true).commit())
                    val library=WallpaperLibrary(ctx)
                    val script=library.saveScript(null,"QA upgrade wallpaper",WallpaperDsl.MATRIX_DATA_EXAMPLE)
                    val png=WallpaperQaFixtures.png()
                    DslImageStore.save(ctx,2,png,script.id)
                    val clip=VideoWallpaperTest().fixture()
                    val video=VideoWallpaperStore.stage(ctx,clip.inputStream()).first
                    check(library.renameVideo(video,"QA upgrade video"))
                    check(ui.edit().putString(VideoWallpaperStore.KEY,video)
                        .putInt("dpWallpaperVideoTint",25).commit())
                    check(library.activate(script))
                    assertEquals(script,library.activeScript())
                    assertEquals(script.id,library.imageGeneration())
                    assertEquals(video,VideoWallpaperStore.selected(ctx))
                    assertTrue(ui.getBoolean("dpWallpaperInside",false))
                    assertEquals(25,ui.getInt("dpWallpaperVideoTint",-1))
                    // Keep the fixture IDs and exact expected bytes across process death/package replacement.
                    File(fixture,"wallpaper-ids.txt").writeText(script.id+"\n"+video)
                    File(fixture,"wallpaper.png").writeBytes(png)
                    File(fixture,"wallpaper.mp4").writeBytes(clip)
                    // Simulate a durable change whose one-shot registration was lost.
                    // Do not schedule it until the replacement APK is installed.
                    assertFalse(auto.getBoolean("periodic",false))
                    assertFalse(auto.getBoolean("changes",false))
                    assertNull(scheduler.getPendingJob(AutoBackup.PERIODIC))
                    assertNull(scheduler.getPendingJob(AutoBackup.CHANGE))
                    val oldAuto=org.json.JSONObject()
                    auto.all["changes"]?.let{oldAuto.put("changes",it)}
                    auto.all["pendingChangeToken"]?.let{oldAuto.put("pendingChangeToken",it)}
                    check(auto.edit().putBoolean("changes",true).commit())
                    val pending=AutoBackup.recordChange(auto)
                    PrivateStorage.write(android.util.AtomicFile(File(fixture,"backup-pending.json")),
                        org.json.JSONObject().put("previous",oldAuto).put("token",pending)
                            .toString().toByteArray(),8192)
                    assertEquals(pending,AutoBackup.pendingChange(auto))
                    assertNull(scheduler.getPendingJob(AutoBackup.CHANGE))
                    key.configure(password)
                    PrivateStorage.write(android.util.AtomicFile(File(fixture,"encrypted.dpb")),
                        key.encrypt("QA private data").toByteArray(),1024*1024)
                    assertTrue(PlatformPackage.signatures(installed).isNotEmpty())
                    android.util.Log.i("DPUpgradeQA","prepared old=$oldCode next=$nextCode")
                }
                "verify"->{
                    assertEquals(nextCode,PlatformPackage.versionCode(installed))
                    assertEquals(version,installed.versionName)
                    val expected=workspace()
                    val actual=store.load()
                    assertEquals(store.encodeWorkspace(expected),store.encodeWorkspace(actual))
                    assertEquals(52,ui.getInt("cellDp",0))
                    assertTrue(ui.getBoolean("dockEnabled",false))
                    val pendingState=org.json.JSONObject(String(PrivateStorage.read(
                        android.util.AtomicFile(File(fixture,"backup-pending.json")),8192),Charsets.UTF_8))
                    val previousAuto=pendingState.getJSONObject("previous")
                    try{
                        assertTrue(auto.getBoolean("changes",false))
                        assertEquals(pendingState.getString("token"),AutoBackup.pendingChange(auto))
                        fun verifyJob(job:android.app.job.JobInfo){
                            assertTrue(job.isPersisted)
                            assertFalse(job.isPeriodic)
                            assertEquals(60000L,job.minLatencyMillis)
                            assertEquals(android.content.ComponentName(ctx,BackupJob::class.java),job.service)
                        }
                        // Android may bring HOME up during package replacement;
                        // startup reconciliation can legitimately restore the job
                        // before this instrumentation process begins.
                        val existing=scheduler.getPendingJob(AutoBackup.CHANGE)
                        if(existing!=null){
                            verifyJob(existing)
                            AutoBackup.schedule(ctx)
                            assertEquals(existing,scheduler.getPendingJob(AutoBackup.CHANGE))
                        }
                        android.util.Log.i("DPUpgradeQA","Post-replacement change job already registered="+(existing!=null))
                        // Independently exercise the missing-job path on both APIs.
                        // This disposable emulator owns the fixture and its job.
                        scheduler.cancel(AutoBackup.CHANGE)
                        assertNull(scheduler.getPendingJob(AutoBackup.CHANGE))
                        assertEquals(pendingState.getString("token"),AutoBackup.pendingChange(auto))
                        AutoBackup.schedule(ctx)
                        val repaired=requireNotNull(scheduler.getPendingJob(AutoBackup.CHANGE))
                        verifyJob(repaired)
                        AutoBackup.schedule(ctx)
                        assertEquals(repaired,scheduler.getPendingJob(AutoBackup.CHANGE))
                        assertEquals(pendingState.getString("token"),AutoBackup.pendingChange(auto))
                    }finally{
                        scheduler.cancel(AutoBackup.CHANGE)
                        check(auto.edit().apply{
                            if(previousAuto.has("changes"))putBoolean("changes",previousAuto.getBoolean("changes"))
                            else remove("changes")
                            if(previousAuto.has("pendingChangeToken"))putString("pendingChangeToken",previousAuto.getString("pendingChangeToken"))
                            else remove("pendingChangeToken")
                        }.commit())
                    }
                    assertNull(scheduler.getPendingJob(AutoBackup.CHANGE))
                    assertEquals("QA private data",BackupCrypto.decrypt(File(fixture,"encrypted.dpb").readText(),password))
                    assertEquals("QA private data after upgrade",BackupCrypto.decrypt(key.encrypt("QA private data after upgrade"),password))
                    assertTrue(runCatching{updates.verified(candidate)}.isFailure)
                    val library=WallpaperLibrary(ctx)
                    val ids=File(fixture,"wallpaper-ids.txt").readLines()
                    assertEquals(2,ids.size)
                    val script=library.scripts().single{it.id==ids[0]}
                    assertEquals("QA upgrade wallpaper",script.name)
                    assertEquals(WallpaperDsl.MATRIX_DATA_EXAMPLE,script.source)
                    assertArrayEquals(File(fixture,"wallpaper.png").readBytes(),DslImageStore.bytes(ctx,2,library.ensureImages(script.id)))
                    assertTrue(ids[1] in library.videos())
                    assertEquals("QA upgrade video",library.videoName(ids[1]))
                    assertArrayEquals(File(fixture,"wallpaper.mp4").readBytes(),VideoWallpaperStore.file(ctx,ids[1]).readBytes())
                    // Assert actual selected layer IDs, not just the presence of files.
                    assertEquals(script,library.activeScript())
                    assertEquals(script.id,library.imageGeneration())
                    assertEquals(ids[1],VideoWallpaperStore.selected(ctx))
                    assertTrue(ui.getBoolean("dpWallpaperInside",false))
                    assertEquals(25,ui.getInt("dpWallpaperVideoTint",-1))
                    assertNull(ui.getString(GifWallpaperStore.KEY,null))
                    assertNull(ui.getString("dpWallpaperSolid",null))
                    assertTrue(library.deactivate(ids[0]))
                    check(ui.edit().remove(VideoWallpaperStore.KEY).commit())
                    assertTrue(library.deleteScript(ids[0]))
                    VideoWallpaperStore.delete(ctx,ids[1]);library.forgetVideo(ids[1])
                    assertFalse(VideoWallpaperStore.file(ctx,ids[1]).exists())
                    // Restore fixture-independent data before the disposable emulator ends.
                    val before=docs.decode(File(fixture,"previous.json").readText())
                    store.save(before.workspace)
                    check(docs.applySettings(ui,before.settings))
                    val oldLocal=org.json.JSONObject(String(PrivateStorage.read(
                        android.util.AtomicFile(File(fixture,"wallpaper-local.json")),8192),Charsets.UTF_8))
                    check(ui.edit().apply{
                        for(k in localWallpaperKeys){
                            if(oldLocal.has(k))putString(k,oldLocal.getString(k))else remove(k)
                        }
                    }.commit())
                    KeyStore.getInstance("AndroidKeyStore").apply{load(null);deleteEntry(keyName)}
                    check(ctx.deleteSharedPreferences(keyPrefs))
                    check(fixture.deleteRecursively())
                    android.util.Log.i("DPUpgradeQA","verified old=$oldCode next=$nextCode")
                }
                else->error("Unknown upgrade phase")
            }
        }finally{
            android.os.StrictMode.setThreadPolicy(previousPolicy)
            password.fill(0.toChar())
        }
    }
}
