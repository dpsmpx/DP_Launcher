// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.job.JobScheduler
import android.content.ComponentName
import android.os.Build
import android.os.UserManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Host-triggered reboot probe, strictly limited to the disposable emulator. */
@RunWith(AndroidJUnit4::class)
class BackupRebootProbeTest{
    @Test fun persistedPeriodicJob(){
        val inst=InstrumentationRegistry.getInstrumentation()
        val args=InstrumentationRegistry.getArguments()
        val phase=args.getString("dpBackupRebootPhase").orEmpty()
        assumeTrue("Only invoked by backup-reboot-qa.sh",phase.isNotEmpty())
        assertEquals("true",args.getString("dpDisposable"))
        assertTrue(Build.HARDWARE in listOf("ranchu","goldfish")||Build.FINGERPRINT.startsWith("generic"))
        val ctx=inst.targetContext
        assertTrue(ctx.getSystemService(UserManager::class.java).isUserUnlocked)
        val prefs=AutoBackup.config(ctx)
        val scheduler=ctx.getSystemService(JobScheduler::class.java)
        val marker=File(ctx.filesDir,"qa-backup-reboot.json")
        val component=ComponentName(ctx,BackupJob::class.java)
        fun verify(){
            val job=requireNotNull(scheduler.getPendingJob(AutoBackup.PERIODIC))
            assertEquals(component,job.service)
            assertTrue(job.isPeriodic)
            assertTrue(job.isPersisted)
            assertEquals(30L*86400000L,job.intervalMillis)
        }
        when(phase){
            "prepare"->{
                check(!marker.exists())
                // A fixture must never replace a previously configured backup job.
                check(!prefs.getBoolean("periodic",false)&&!prefs.getBoolean("changes",false))
                check(scheduler.getPendingJob(AutoBackup.PERIODIC)==null&&scheduler.getPendingJob(AutoBackup.CHANGE)==null)
                val old=org.json.JSONObject()
                for(key in listOf("periodic","days")){
                    val value=prefs.all[key]
                    if(value!=null)old.put(key,value)
                }
                PrivateStorage.write(android.util.AtomicFile(marker),old.toString().toByteArray(),1024)
                check(prefs.edit().putBoolean("periodic",true).putInt("days",30).commit())
                AutoBackup.schedule(ctx)
                verify()
            }
            "verify"->{
                val old=org.json.JSONObject(String(PrivateStorage.read(android.util.AtomicFile(marker),1024),Charsets.UTF_8))
                try{
                    assertTrue(prefs.getBoolean("periodic",false))
                    assertEquals(30,prefs.getInt("days",0))
                    // Host checks the real JobScheduler before starting this
                    // instrumentation: Android may force-stop the target on launch.
                    // Validate the persisted settings and idempotent reconciliation
                    // even if instrumentation itself cancelled the registered job.
                    AutoBackup.schedule(ctx)
                    verify()
                    assertFalse(AutoBackup.syncPeriodic(scheduler,component,30L*86400000L))
                }finally{
                    scheduler.cancel(AutoBackup.PERIODIC)
                    check(prefs.edit().apply{
                        if(old.has("periodic"))putBoolean("periodic",old.getBoolean("periodic"))else remove("periodic")
                        if(old.has("days"))putInt("days",old.getInt("days"))else remove("days")
                    }.commit())
                    android.util.AtomicFile(marker).delete()
                    assertFalse(marker.exists())
                }
            }
            else->error("Invalid reboot probe phase")
        }
    }
}
