// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.widget.EditText
import android.widget.LinearLayout
import android.content.SharedPreferences
import com.dpsmpx.dplauncher.core.BackupPreview
import java.io.File

/** Activity-scoped password entry and explicit backup share handoff. */
internal class BackupDialogs(private val activity:Activity,private val message:(Int)->Unit){
    private fun dp(value:Int)=(value*activity.resources.displayMetrics.density+0.5f).toInt()
    fun password(confirm:Boolean,action:(CharArray)->Unit){
        val box=LinearLayout(activity).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(16),dp(8),dp(16),dp(8))}
        fun field()=EditText(activity).apply{hint=activity.getString(R.string.backup_password);inputType=android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD;isSaveEnabled=false;isSingleLine=true}
        val first=field();box.addView(first)
        val second=if(confirm)field().also{box.addView(it)}else null
        val d=AlertDialog.Builder(activity).setTitle(R.string.backup_password).setView(box).setPositiveButton(android.R.string.ok,null).setNegativeButton(android.R.string.cancel,null).create()
        d.setOnShowListener{d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{
            if(first.text.isEmpty()||first.text.length>1024||(second!=null&&!android.text.TextUtils.equals(first.text,second.text))){
                first.error=activity.getString(R.string.backup_password_error);return@setOnClickListener
            }
            val pass=CharArray(first.text.length){first.text[it]};first.text.clear();second?.text?.clear();d.dismiss()
            action(pass)
        }};d.setOnDismissListener{first.text.clear();second?.text?.clear()};d.show()
    }
    fun share(uri:Uri,encrypted:Boolean){
        val intent=Intent(Intent.ACTION_SEND).apply{
            type=if(encrypted)"application/octet-stream" else "application/json"
            putExtra(Intent.EXTRA_STREAM,uri);clipData=android.content.ClipData.newRawUri("Backup",uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching{activity.startActivity(Intent.createChooser(intent,activity.getString(R.string.backup_share)))}.onFailure{message(R.string.backup_failed)}
    }

    fun mainMenu(selected:(BackupMenuAction)->Unit){
        val actions=BackupMenuAction.values()
        AlertDialog.Builder(activity).setTitle(R.string.backup_title)
            .setItems(actions.map{activity.getString(it.label)}.toTypedArray()){_,index->selected(actions[index])}.show()
    }
    fun inventoryFormat(selected:(InventoryFormat)->Unit){
        val formats=InventoryFormat.values()
        AlertDialog.Builder(activity).setItems(formats.map{it.name}.toTypedArray()){_,index->selected(formats[index])}.show()
    }
    fun shareChoice(selected:(Boolean)->Unit){
        AlertDialog.Builder(activity).setItems(arrayOf(activity.getString(R.string.backup_share_plain),activity.getString(R.string.backup_encrypt_export))){_,index->
            selected(index==1)
        }.show()
    }
    fun confirmArchive(notice:Int,confirmed:()->Unit){
        AlertDialog.Builder(activity).setMessage(notice).setNegativeButton(android.R.string.cancel,null)
            .setPositiveButton(android.R.string.ok){_,_->confirmed()}.show()
    }
    fun autoDays(selected:(Int)->Unit){
        val values=intArrayOf(1,3,7,14,30)
        AlertDialog.Builder(activity).setItems(values.map{it.toString()}.toTypedArray()){_,index->selected(values[index])}.show()
    }
    fun confirmBackupNow(destination:String,protection:String,retention:Int,confirmed:()->Unit){
        AlertDialog.Builder(activity).setTitle(R.string.backup_now)
            .setMessage(activity.getString(R.string.backup_now_confirm,destination,protection,retention))
            .setPositiveButton(android.R.string.ok){_,_->confirmed()}
            .setNegativeButton(android.R.string.cancel,null).show()
    }

    /** Present the current status only; scheduling and preferences remain with the caller. */
    fun autoOptions(p:SharedPreferences):Array<String>{
        val last=p.getLong("lastSuccess",0L)
        val status=if(last==0L)activity.getString(R.string.backup_never)else java.text.DateFormat.getDateTimeInstance().format(java.util.Date(last))
        val changesEnabled=p.getBoolean("changes",false)
        val changeStatus=if(AutoBackup.pendingChange(p)!=null)
            " · "+activity.getString(if(changesEnabled)R.string.backup_change_pending else R.string.backup_change_paused)
        else ""
        val errorStatus=when(p.getString("lastError",null)){
            null->""
            "schedule_failed"->" · "+activity.getString(R.string.backup_schedule_failed)
            else->" · "+activity.getString(R.string.backup_failed)
        }
        return arrayOf(
            activity.getString(R.string.backup_periodic)+": "+p.getBoolean("periodic",false),
            activity.getString(R.string.backup_changes)+": "+changesEnabled+changeStatus,
            activity.getString(R.string.backup_interval)+": "+p.getInt("days",1),
            activity.getString(R.string.backup_retention)+": "+p.getInt("retention",7),
            activity.getString(R.string.backup_auto_encrypted)+": "+p.getBoolean("encrypted",false),
            activity.getString(R.string.backup_last)+": "+status+errorStatus,
            activity.getString(R.string.backup_destination)+": "+activity.getString(if(p.contains("tree"))R.string.backup_external else R.string.backup_local),
            activity.getString(R.string.backup_notify)+": "+p.getBoolean("notifyErrors",false),
            activity.getString(R.string.backup_change_password),
            activity.getString(R.string.backup_now)
        )
    }
    fun inventory(summary:BackupPreview.InventorySummary){
        val detail=summary.missingPreview.joinToString("\n"){it.label.ifBlank{it.packageName}+" · "+it.packageName}
        val text=activity.getString(R.string.inventory_summary,summary.total,summary.installed,summary.missing)+"\n\n"+detail
        AlertDialog.Builder(activity).setTitle(R.string.inventory_import).setMessage(text)
            .setPositiveButton(android.R.string.ok,null).show()
    }
    fun confirmRestore(summary:BackupPreview.RestoreSummary,restore:()->Unit){
        AlertDialog.Builder(activity).setTitle(R.string.backup_import)
            .setMessage(activity.getString(R.string.backup_summary,summary.items,summary.folders,summary.absentApps))
            .setPositiveButton(android.R.string.ok){_,_->restore()}
            .setNegativeButton(android.R.string.cancel,null).show()
    }
    /** UI-only selection; the caller checks permission, lock, and current SAF tree again before I/O. */
    fun externalCopies(copies:List<SafBackupTarget.Copy>,selected:(SafBackupTarget.Copy,Boolean)->Unit){
        if(copies.isEmpty()){message(R.string.backup_never);return}
        val date=java.text.DateFormat.getDateTimeInstance()
        val labels=copies.map{date.format(java.util.Date(it.timestamp))+" · "+
            activity.getString(if(it.encrypted)R.string.backup_protected else R.string.backup_unprotected)}
        AlertDialog.Builder(activity).setTitle(R.string.backup_external_copies).setItems(labels.toTypedArray()){_,index->
            val copy=copies[index]
            copyActions(copy.name){share->selected(copy,share)}
        }.show()
    }
    fun localCopies(copies:List<File>,selected:(File,Boolean)->Unit){
        if(copies.isEmpty()){message(R.string.backup_never);return}
        AlertDialog.Builder(activity).setTitle(R.string.backup_local).setItems(copies.map{it.name}.toTypedArray()){_,index->
            copyActions(null){share->selected(copies[index],share)}
        }.show()
    }
    private fun copyActions(title:String?,selected:(Boolean)->Unit){
        val dialog=AlertDialog.Builder(activity)
        if(title!=null)dialog.setTitle(title)
        dialog.setItems(arrayOf(activity.getString(R.string.backup_import),activity.getString(R.string.backup_share))){_,choice->
            selected(choice==1)
        }.show()
    }
}
