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
            phase in setOf("prepare","verify","execute-prepare","execute-verify")){
            val result=runCatching{
                if(phase.startsWith("execute-"))executionProbe(phase=="execute-prepare")
                else probe(phase)
            }
            result.onFailure{android.util.Log.e("DPBackup","QA reboot "+phase,it)}
            val status=if(result.isSuccess)"OK" else "FAIL"
            PrivateStorage.write(AtomicFile(File(filesDir,"qa-backup-reboot-result.txt")),
                "$phase $status".toByteArray(),128)
        }
        finish()
    }
    /** Exercise the real production JobService, never call AutoBackup.run directly. */
    private fun executionProbe(prepare:Boolean){
        check(getSystemService(UserManager::class.java).isUserUnlocked)
        val p=AutoBackup.config(this)
        val ui=getSharedPreferences("ui",MODE_PRIVATE)
        val s=getSystemService(JobScheduler::class.java)
        val store=WorkspaceStore(this)
        val docs=BackupDocuments(this,store)
        val marker=AtomicFile(File(filesDir,"qa-backup-execution.json"))
        val previous=AtomicFile(File(filesDir,"qa-backup-execution-workspace.json"))
        val live=AtomicFile(File(filesDir,"workspace.json"))
        val keys=listOf("changes","encrypted","tree","retention","lastSuccess","lastError","pendingChangeToken")
        val fixture=com.dpsmpx.dplauncher.core.Workspace().apply{
            check(reconcile(emptyList()))
            check(createFolder("folder:qa-job-execution","QA job execution",com.dpsmpx.dplauncher.core.Workspace.ROOT))
        }
        fun restoreSettings(saved:JSONObject){
            check(p.edit().apply{
                for(k in keys){
                    if(!saved.has(k)){remove(k);continue}
                    when(k){
                        "changes","encrypted"->putBoolean(k,saved.getBoolean(k))
                        "retention"->putInt(k,saved.getInt(k))
                        "lastSuccess"->putLong(k,saved.getLong(k))
                        else->putString(k,saved.getString(k))
                    }
                }
            }.commit())
        }
        if(prepare){
            check(!PrivateStorage.committed(marker)&&!PrivateStorage.committed(previous))
            check(!p.getBoolean("periodic",false)&&!p.getBoolean("changes",false))
            check(s.getPendingJob(AutoBackup.PERIODIC)==null&&s.getPendingJob(AutoBackup.CHANGE)==null)
            check(AutoBackup.copies(this).isEmpty())
            val before=JSONObject()
            for(k in keys)p.all[k]?.let{before.put(k,it)}
            val hadWorkspace=PrivateStorage.committed(live)
            if(hadWorkspace)PrivateStorage.write(previous,PrivateStorage.read(live,WorkspaceStore.MAX_BYTES),WorkspaceStore.MAX_BYTES)
            val state=JSONObject().put("prefs",before).put("hadWorkspace",hadWorkspace)
            ui.all["cellDp"]?.let{state.put("cellDp",it)}
            PrivateStorage.write(marker,state.toString().toByteArray(),8192)
            store.save(fixture)
            check(ui.edit().putInt("cellDp",64).commit())
            check(p.edit().putBoolean("changes",true).putBoolean("encrypted",false)
                .remove("tree").putInt("retention",3).remove("lastSuccess").remove("lastError").commit())
            AutoBackup.changed(this)
            check(AutoBackup.pendingChange(p)!=null)
            val job=checkNotNull(s.getPendingJob(AutoBackup.CHANGE))
            check(job.isPersisted&&!job.isPeriodic&&job.service==ComponentName(this,BackupJob::class.java))
        }else{
            val state=JSONObject(String(PrivateStorage.read(marker,8192),Charsets.UTF_8))
            check(p.getLong("lastSuccess",0)>0&&!p.contains("lastError"))
            check(AutoBackup.pendingChange(p)==null)
            val copy=AutoBackup.copies(this).single()
            val decoded=docs.decode(AutoBackup.readCopy(this,copy))
            check(decoded.settings["cellDp"]==64)
            check(decoded.workspace.get("folder:qa-job-execution")?.label=="QA job execution")
            check(store.encodeWorkspace(decoded.workspace)==store.encodeWorkspace(fixture))
            s.cancel(AutoBackup.CHANGE)
            restoreSettings(state.getJSONObject("prefs"))
            check(ui.edit().apply{
                if(state.has("cellDp"))putInt("cellDp",state.getInt("cellDp"))else remove("cellDp")
            }.commit())
            synchronized(WorkspaceStore.IO_LOCK){
                if(state.getBoolean("hadWorkspace"))
                    PrivateStorage.write(live,PrivateStorage.read(previous,WorkspaceStore.MAX_BYTES),WorkspaceStore.MAX_BYTES)
                else live.delete()
            }
            check(copy.delete())
            previous.delete()
            marker.delete()
            check(!PrivateStorage.committed(previous)&&!PrivateStorage.committed(marker))
            check(AutoBackup.copies(this).isEmpty())
        }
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
                job.intervalMillis==interval&&job.flexMillis==129600000L)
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
