// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.BroadcastReceiver
import android.content.Intent
import android.util.AtomicFile
import java.io.File
import java.util.UUID
import java.util.concurrent.Executors
import com.dpsmpx.dplauncher.core.BackupCrypto

object AutoBackup {
    const val PERIODIC=7411
    const val CHANGE=7412
    const val MANUAL=7413
    private const val DAY=86400000L
    private val lock=Any()
    private val scheduleLock=Any()
    private const val CHANGE_DELAY=60000L
    private const val CHANGE_TOKEN="pendingChangeToken"
    // A completed one-shot job can still appear in JobScheduler until the
    // asynchronous jobFinished callback is processed by the system.
    private var changeFinishing=false
    internal fun pendingChange(p:android.content.SharedPreferences):String?=
        runCatching{p.getString(CHANGE_TOKEN,null)}.getOrNull()
    internal fun recordChange(p:android.content.SharedPreferences):String=synchronized(scheduleLock){
        val token=UUID.randomUUID().toString()
        check(p.edit().putString(CHANGE_TOKEN,token).commit()){"Change marker not durable"}
        token
    }
    internal fun retryChange(p:android.content.SharedPreferences,ok:Boolean):Boolean=
        p.getBoolean("changes",false)&&(!ok||pendingChange(p)!=null)
    internal fun changeStarted()=synchronized(scheduleLock){changeFinishing=false}
    internal fun finishChange(p:android.content.SharedPreferences,ok:Boolean,finish:(Boolean)->Unit)=synchronized(scheduleLock){
        val retry=retryChange(p,ok)
        changeFinishing=!retry
        finish(retry)
    }
    private fun reconcileChange(context:Context,enabled:Boolean){
        val p=config(context)
        val s=scheduler(context)
        val dirty=pendingChange(p)!=null
        if(!enabled){
            syncChange(s,ComponentName(context,BackupJob::class.java),false)
            changeFinishing=false
        }else if(dirty||s.getPendingJob(CHANGE)!=null&&!changeFinishing){
            val replaced=syncChange(s,ComponentName(context,BackupJob::class.java),true,
                replace=dirty&&changeFinishing)
            if(replaced)changeFinishing=false
        }
    }
    // Android enforces a flex of at least five percent of the interval.
    internal fun periodicFlex(interval:Long)=maxOf(3600000L,interval/20,JobInfo.getMinFlexMillis())
    fun config(context:Context)=context.getSharedPreferences("auto_backup",Context.MODE_PRIVATE)
    private fun scheduler(context:Context)=context.getSystemService(JobScheduler::class.java)
    fun schedule(context:Context)=synchronized(scheduleLock){
        val p=config(context);val s=scheduler(context)
        val snapshot=p.all
        val component=ComponentName(context,BackupJob::class.java)
        // A persisted dirty marker repairs a lost one-shot job on HOME/boot.
        // Opening HOME without a pending change never creates a new job.
        reconcileChange(context,snapshot["changes"]==true)
        val interval=if(snapshot["periodic"]==true)((snapshot["days"] as? Int) ?: 1).coerceIn(1,30)*DAY else null
        syncPeriodic(s,component,interval)
        Unit
    }
    // Scheduling the same periodic job replaces its existing timing window.
    // HOME creation and settings refresh must not restart that window.
    internal fun syncPeriodic(s:JobScheduler,component:ComponentName,interval:Long?):Boolean{
        val existing=s.getPendingJob(PERIODIC)
        if(interval==null){
            if(existing==null)return false
            s.cancel(PERIODIC);return true
        }
        val flex=periodicFlex(interval)
        if(existing!=null&&existing.isPeriodic&&existing.isPersisted&&
            existing.intervalMillis==interval&&existing.flexMillis==flex&&existing.service==component)return false
        // Use the narrowest requested window allowed by Android (at least one hour).
        check(s.schedule(JobInfo.Builder(PERIODIC,component)
            .setPeriodic(interval,flex).setPersisted(true).build())==JobScheduler.RESULT_SUCCESS)
        return true
    }
    internal fun syncChange(s:JobScheduler,component:ComponentName,enabled:Boolean,replace:Boolean=false):Boolean{
        val existing=s.getPendingJob(CHANGE)
        if(!enabled){
            if(existing==null)return false
            s.cancel(CHANGE);return true
        }
        if(!replace&&existing!=null&&!existing.isPeriodic&&existing.isPersisted&&
            existing.minLatencyMillis==CHANGE_DELAY&&existing.service==component)return false
        check(s.schedule(JobInfo.Builder(CHANGE,component)
            .setMinimumLatency(CHANGE_DELAY).setPersisted(true).build())==JobScheduler.RESULT_SUCCESS)
        return true
    }
    fun changed(context:Context)=synchronized(scheduleLock){
        val p=config(context)
        if(!p.getBoolean("changes",false))return@synchronized
        runCatching{
            recordChange(p)
            reconcileChange(context,true)
        }.onFailure{
                config(context).edit().putString("lastError","schedule_failed").apply()
                runCatching{BackupNotices.failed(context)}
            }
        Unit
    }
    fun directory(context:Context)=File(context.filesDir,"backups").apply{mkdirs()}
    private val localName=Regex("[0-9]{13}-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(json|dpb)")
    fun copies(context:Context):List<File> = directory(context).listFiles()?.filter{it.isFile&&localName.matches(it.name)}
        ?.sortedByDescending{it.name} ?: emptyList()
    fun readCopy(context:Context,copy:File):String=synchronized(lock){
        require(copies(context).any{it==copy}){"Backup no longer available"}
        val raw=copy.inputStream().use{BackupDocuments.decodeUtf8(PrivateStorage.readBounded(it,12*1024*1024))}
        require(BackupCrypto.encrypted(raw)==(copy.extension=="dpb")){"Backup format mismatch"}
        if(copy.extension=="json")BackupDocuments(context,WorkspaceStore(context)).decode(raw)
        raw
    }
    fun run(context:Context,job:Int,stopped:()->Boolean):Boolean=synchronized(lock){
        val p=config(context)
        require(job in setOf(PERIODIC,CHANGE,MANUAL))
        if(stopped())return@synchronized false
        if(job==PERIODIC&&!p.getBoolean("periodic",false)||job==CHANGE&&!p.getBoolean("changes",false))return@synchronized true
        val encrypted=p.getBoolean("encrypted",false)
        val target=p.getString("tree",null)
        val keep=p.getInt("retention",7).coerceIn(1,30)
        fun cancelled()=stopped()||encrypted!=p.getBoolean("encrypted",false)||target!=p.getString("tree",null)||
            keep!=p.getInt("retention",7).coerceIn(1,30)||
            (job==PERIODIC&&!p.getBoolean("periodic",false))||(job==CHANGE&&!p.getBoolean("changes",false))
        try{
            // Capture before the snapshot. A concurrent mutation may cause
            // an extra backup, but must never be acknowledged by an older copy.
            val captured=if(job==CHANGE)synchronized(scheduleLock){pendingChange(p)}else null
            val raw=synchronized(WorkspaceStore.IO_LOCK){
                val store=WorkspaceStore(context)
                val documents=BackupDocuments(context,store)
                val prefs=context.getSharedPreferences("ui",Context.MODE_PRIVATE)
                // Never export a mixed layout/preferences state while an import is pending.
                check(!RestoreJournal(context,store,documents).hasPending())
                val w=store.load()
                require(w.initialized)
                documents.encode(w,prefs).also{documents.decode(it)}
            }
            if(cancelled())return@synchronized false
            val data=if(encrypted)BackupKey(context).encrypt(raw) else raw
            if(cancelled())return@synchronized false
            if(target!=null){
                SafBackupTarget(context,android.net.Uri.parse(target)).write(data,encrypted,keep){
                    cancelled()
                }
            }else{
                val name=System.currentTimeMillis().toString()+"-"+UUID.randomUUID()+if(encrypted)".dpb" else ".json"
                val file=AtomicFile(File(directory(context),name))
                val bytes=data.toByteArray(Charsets.UTF_8)
                val before=copies(context).toSet()
                check(!file.baseFile.exists())
                PrivateStorage.write(file,bytes,12*1024*1024){
                    check(!cancelled())
                }
                check(!cancelled())
                // Readback succeeded; only now may retention remove previous copies.
                // Keep the new verified AtomicFile even after a backwards clock change.
                val saved=copies(context)
                check(file.baseFile in saved)
                saved.filterNot{it.name==name}.drop(keep-1).filter{it in before}.forEach{
                    check(!cancelled())
                    // Verify the exact newly committed bytes before each destructive
                    // rotation, not merely the existence of a filename.
                    check(file.baseFile.isFile&&PrivateStorage.read(file,12*1024*1024).contentEquals(bytes))
                    check(!cancelled())
                    if(it.isFile)check(it.delete())
                }
                check(!cancelled())
            }
            synchronized(scheduleLock){
                check(!cancelled())
                val editor=p.edit().putLong("lastSuccess",System.currentTimeMillis()).remove("lastError")
                if(captured!=null&&pendingChange(p)==captured)editor.remove(CHANGE_TOKEN)
                check(editor.commit()){"Backup completion not durable"}
            }
            runCatching{BackupNotices.clear(context)}
            true
        }catch(e:Exception){
            if(cancelled())return@synchronized false
            p.edit().putString("lastError","backup_failed").apply()
            runCatching{BackupNotices.failed(context)}
            false
        }
    }
}
/** Credential-protected settings are available after BOOT_COMPLETED, not direct boot. */
class BackupBootReceiver:BroadcastReceiver(){
    override fun onReceive(context:Context,intent:Intent){
        if(intent.action!=Intent.ACTION_BOOT_COMPLETED)return
        if(!context.getSystemService(android.os.UserManager::class.java).isUserUnlocked)return
        // Only reconcile the user-enabled schedule. Never run backup I/O in a receiver.
        runCatching{AutoBackup.schedule(context)}.onSuccess{
            android.util.Log.i("DPBackup","Boot schedule reconciled")
        }.onFailure{
            android.util.Log.w("DPBackup","Boot schedule reconciliation failed",it)
            AutoBackup.config(context).edit().putString("lastError","schedule_failed").apply()
            runCatching{BackupNotices.failed(context)}
        }
    }
}
class BackupJob:JobService(){
    private val executor=Executors.newSingleThreadExecutor()
    private val running=java.util.concurrent.ConcurrentHashMap<Int,Any>()
    override fun onStartJob(params:JobParameters):Boolean{
        val token=Any();running[params.jobId]=token
        if(params.jobId==AutoBackup.CHANGE)AutoBackup.changeStarted()
        executor.execute{
            val ok=AutoBackup.run(applicationContext,params.jobId){running[params.jobId]!==token}
            android.os.Handler(mainLooper).post{
                // Stop/replacement may occur after the worker finishes but before
                // the callback reaches the main thread.
                if(running.remove(params.jobId,token)){
                    if(params.jobId==AutoBackup.CHANGE)
                        AutoBackup.finishChange(AutoBackup.config(applicationContext),ok){retry->jobFinished(params,retry)}
                    else jobFinished(params,false)
                }
            }
        }
        return true
    }
    override fun onStopJob(params:JobParameters):Boolean{running.remove(params.jobId);return true}
    override fun onDestroy(){running.clear();executor.shutdownNow();super.onDestroy()}
}
