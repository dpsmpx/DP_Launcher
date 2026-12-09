// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.Activity
import android.app.job.JobScheduler
import android.content.ComponentName
import android.os.Build
import android.os.Bundle
import android.os.UserManager
import android.util.AtomicFile
import java.io.File
import org.json.JSONObject

/** Debug-only shell probe. Does not use instrumentation to create or inspect the live job. */
class BackupRebootProbeActivity:Activity(){
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        val phase=intent.getStringExtra("dpBackupRebootPhase").orEmpty()
        if(intent.getBooleanExtra("dpDisposable",false)&&
            (Build.HARDWARE in listOf("ranchu","goldfish")||Build.FINGERPRINT.startsWith("generic"))&&
            phase in setOf("prepare","verify")){
            val result=runCatching{probe(phase)}
            result.onFailure{android.util.Log.e("DPBackup","QA reboot "+phase,it)}
            val status=if(result.isSuccess)"OK" else "FAIL"
            PrivateStorage.write(AtomicFile(File(filesDir,"qa-backup-reboot-result.txt")),
                "$phase $status".toByteArray(),128)
        }
        finish()
    }
    private fun probe(phase:String){
        check(getSystemService(UserManager::class.java).isUserUnlocked)
        val prefs=AutoBackup.config(this)
        val scheduler=getSystemService(JobScheduler::class.java)
        val marker=AtomicFile(File(filesDir,"qa-backup-reboot.json"))
        val component=ComponentName(this,BackupJob::class.java)
        val interval=30L*86400000L
        fun verify(){
            val job=checkNotNull(scheduler.getPendingJob(AutoBackup.PERIODIC)){"Periodic job missing"}
            check(job.service==component&&job.isPeriodic&&job.isPersisted&&
                job.intervalMillis==interval&&job.flexMillis==AutoBackup.PERIODIC_FLEX)
        }
        if(phase=="prepare"){
            check(!PrivateStorage.committed(marker))
            check(!prefs.getBoolean("periodic",false)&&!prefs.getBoolean("changes",false))
            check(scheduler.getPendingJob(AutoBackup.PERIODIC)==null&&scheduler.getPendingJob(AutoBackup.CHANGE)==null)
            val old=JSONObject()
            for(key in listOf("periodic","days"))prefs.all[key]?.let{old.put(key,it)}
            PrivateStorage.write(marker,old.toString().toByteArray(),1024)
            check(prefs.edit().putBoolean("periodic",true).putInt("days",30).commit())
            AutoBackup.schedule(this)
            verify()
        }else{
            val old=JSONObject(String(PrivateStorage.read(marker,1024),Charsets.UTF_8))
            try{
                check(prefs.getBoolean("periodic",false)&&prefs.getInt("days",0)==30)
                // No schedule repair before verification, including after process restart.
                verify()
                check(!AutoBackup.syncPeriodic(scheduler,component,interval))
            }finally{
                scheduler.cancel(AutoBackup.PERIODIC)
                check(prefs.edit().apply{
                    if(old.has("periodic"))putBoolean("periodic",old.getBoolean("periodic"))else remove("periodic")
                    if(old.has("days"))putInt("days",old.getInt("days"))else remove("days")
                }.commit())
                marker.delete()
                check(!PrivateStorage.committed(marker))
            }
        }
    }
}
