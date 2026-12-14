// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.dpsmpx.dplauncher.core.*
import java.util.concurrent.Executors

/** Main-thread owned updater UI, serial background requests and installation handoff.
 * Activity remains the owner of resume state; no service or network work on creation.
 */
internal class LauncherUpdateController(
    private val activity:Activity,
    private val resumed:()->Boolean,
    private val documentMessage:(Int)->Unit
){
    private val updates by lazy{ReleaseUpdates(activity)}
    private val installedHistory by lazy{InstalledHistory(activity)}
    private val updatePrefs by lazy{activity.getSharedPreferences("updates",Context.MODE_PRIVATE)}
    private val updateWorker=Executors.newSingleThreadExecutor()
    private var updateBusy=false
    private var pendingInstall:ReleaseUpdates.Candidate?=null
    private var closed=false

    fun observeInstalled(){
        if(!closed)runCatching{
            val version=updates.installedVersion()
            installedHistory.observe(version.code,version.name)
        }
    }
    fun resumeEligible(){
        if(closed)return
        pendingInstall?.let{candidate->
            pendingInstall=null
            if(activity.packageManager.canRequestPackageInstalls())installUpdate(candidate)
        }
        if(updatePrefs.getBoolean("auto",false)&&System.currentTimeMillis()-updatePrefs.getLong("lastAttempt",0L)>=86400000L)checkUpdate(false)
    }
    fun close(){
        if(closed)return
        closed=true
        pendingInstall=null
        updateWorker.shutdownNow()
    }
    private fun openChangelog(tag:String?=null,hasLocalizedNotes:Boolean=true){
        val lang=AppLanguage.resolved(activity)
        val name=if(lang=="ru")"CHANGELOG.md" else "CHANGELOG.en.md"
        val url=if(tag!=null){
            if(hasLocalizedNotes)ReleaseHistory.changelog(lang,tag) else "https://github.com/"+UpdatePolicy.REPO+"/blob/"+tag+"/docs/CHANGELOG.md"
        }else "https://github.com/"+UpdatePolicy.REPO+"/blob/main/docs/"+name
        runCatching{activity.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url)))}.onFailure{documentMessage(R.string.launch_error)}
    }
    private fun formatHistory(notes:List<ReleaseNote>,floor:Long?,from:Long,target:Long,heading:String):String{
        val history=ReleaseHistory.since(notes,from,target)
        if(history.isEmpty())return activity.getString(R.string.update_notes_unavailable)
        val lang=AppLanguage.resolved(activity)
        val text=heading+"\n\n"+history.joinToString("\n\n"){note->
            note.version+"\n"+note.lines(lang).joinToString("\n"){"• "+it}
        }
        return if(floor!=null&&from<floor)text+"\n\n"+activity.getString(R.string.update_history_partial) else text
    }
    private fun updateNotes(candidate:ReleaseUpdates.Candidate):String{
        val installed=updates.installedVersion()
        return formatHistory(candidate.notes,candidate.historyFloor,installed.code,candidate.code,
            activity.getString(R.string.update_notes_since,installed.name))
    }
    private fun showInstalledHistory(all:Boolean=false){
        val installed=updates.installedVersion()
        val code=installed.code;val version=installed.name
        val previous=installedHistory.state().previous?.takeIf{it.code<code&&!all}
        val bundle=installedHistory.bundled(code,version)
        val from=previous?.code ?: (bundle.floor ?: 0L)
        val heading=if(previous!=null)activity.getString(R.string.update_notes_since,previous.name)
            else activity.getString(R.string.update_history_installed,version)
        val dialog=AlertDialog.Builder(activity).setTitle(R.string.update_installed_changes)
            .setMessage(formatHistory(bundle.notes,bundle.floor,from,code,heading))
            .setPositiveButton(android.R.string.ok,null)
            .setNeutralButton(R.string.update_changelog,null)
            .apply{if(previous!=null)setNegativeButton(R.string.update_history_all){_,_->showInstalledHistory(true)}}
            .create()
        dialog.setOnShowListener{dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener{openChangelog()}}
        dialog.show()
    }
    fun showMenu(){
        if(closed||activity.isDestroyed||activity.isFinishing)return
        fun enabledLabel(key:String)=activity.getString(if(updatePrefs.getBoolean(key,false))R.string.update_on else R.string.update_off)
        val options=arrayOf(activity.getString(R.string.update_check),activity.getString(R.string.update_auto)+": "+enabledLabel("auto"),
            activity.getString(R.string.update_pre)+": "+enabledLabel("pre"),activity.getString(R.string.update_releases),activity.getString(R.string.update_changelog),activity.getString(R.string.update_installed_changes))
        AlertDialog.Builder(activity).setTitle(activity.getString(R.string.updates_title)+" · "+updates.version()).setItems(options){_,i->
            when(i){
                0->checkUpdate(true)
                1->{updatePrefs.edit().putBoolean("auto",!updatePrefs.getBoolean("auto",false)).apply();showMenu()}
                2->{updatePrefs.edit().putBoolean("pre",!updatePrefs.getBoolean("pre",false)).apply();showMenu()}
                3->runCatching{activity.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/dpsmpx/DP_Launcher/releases")))}
                4->openChangelog()
                5->showInstalledHistory()
            }
        }.show()
    }
    private fun checkUpdate(manual:Boolean){
        if(closed)return
        if(updateBusy){if(manual)documentMessage(R.string.update_busy);return}
        updateBusy=true
        updatePrefs.edit().putLong("lastAttempt",System.currentTimeMillis()).apply()
        val pre=updatePrefs.getBoolean("pre",false)
        if(manual)documentMessage(R.string.update_busy)
        updateWorker.execute{
            val result=runCatching{updates.findUpdate(pre)}
            activity.runOnUiThread{
                updateBusy=false
                if(closed||activity.isDestroyed||activity.isFinishing||!resumed())return@runOnUiThread
                if(pre!=updatePrefs.getBoolean("pre",false)){
                    if(manual)documentMessage(R.string.update_channel_changed)
                    return@runOnUiThread
                }
                result.onSuccess{scan->
                    val candidate=scan.candidate
                    if(candidate==null){
                        if(manual)documentMessage(if(scan.incomplete)R.string.update_partial_none else R.string.update_none)
                    }else if(manual||updatePrefs.getBoolean("auto",false)){
                        val message=activity.getString(R.string.update_summary,candidate.version,candidate.code,candidate.size/1048576.0)+
                            "\n\n"+updateNotes(candidate)+(if(scan.incomplete)"\n\n"+activity.getString(R.string.update_partial_available) else "")
                        val dialog=AlertDialog.Builder(activity).setTitle(R.string.update_available)
                            .setMessage(activity.getString(R.string.update_installed_version,updates.version())+"\n"+message)
                            .setPositiveButton(R.string.update_download){_,_->downloadUpdate(candidate)}
                            .setNeutralButton(R.string.update_changelog,null)
                            .setNegativeButton(android.R.string.cancel,null).create()
                        dialog.setOnShowListener{
                            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener{openChangelog(candidate.tag,candidate.notes.isNotEmpty())}
                        }
                        dialog.show()
                    }
                }.onFailure{if(manual)documentMessage(R.string.update_error)}
            }
        }
    }
    private fun downloadUpdate(candidate:ReleaseUpdates.Candidate){
        if(closed||updateBusy)return
        updateBusy=true;documentMessage(R.string.update_busy)
        updateWorker.execute{
            val result=runCatching{updates.download(candidate)}
            activity.runOnUiThread{
                updateBusy=false
                if(closed||activity.isDestroyed||activity.isFinishing||!resumed())return@runOnUiThread
                result.onSuccess{
                    AlertDialog.Builder(activity).setTitle(R.string.update_available)
                        .setMessage(activity.getString(R.string.update_verified)+"\n\n"+updateNotes(candidate))
                        .setPositiveButton(R.string.update_install){_,_->installUpdate(candidate)}
                        .setNegativeButton(android.R.string.cancel,null).show()
                }.onFailure{documentMessage(R.string.update_verify_error)}
            }
        }
    }
    private fun installUpdate(candidate:ReleaseUpdates.Candidate){
        if(closed||updateBusy)return
        if(!activity.packageManager.canRequestPackageInstalls()){
            pendingInstall=candidate
            runCatching{activity.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+activity.packageName)))}
                .onFailure{pendingInstall=null;documentMessage(R.string.update_error)}
            return
        }
        updateBusy=true
        updateWorker.execute{
            val result=runCatching{updates.verified(candidate)}
            activity.runOnUiThread{
                updateBusy=false
                if(closed||activity.isDestroyed||activity.isFinishing||!resumed())return@runOnUiThread
                result.onSuccess{
                    val uri=UpdateProvider.uri(activity,candidate.digest)
                    val intent=Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    runCatching{activity.startActivity(intent)}.onFailure{documentMessage(R.string.update_error)}
                }.onFailure{documentMessage(R.string.update_verify_error)}
            }
        }
    }
}
