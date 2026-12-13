// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.widget.EditText
import android.widget.LinearLayout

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
}
