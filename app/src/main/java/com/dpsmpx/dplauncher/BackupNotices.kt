// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher
import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
object BackupNotices{
    private const val CHANNEL="backup-errors"
    private const val ID=7413
    fun failed(context:Context){
        if(!AutoBackup.config(context).getBoolean("notifyErrors",false))return
        if(Build.VERSION.SDK_INT>=33&&context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return
        val manager=context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL,AppLanguage.text(context,R.string.backup_auto),NotificationManager.IMPORTANCE_DEFAULT))
        if(!manager.areNotificationsEnabled())return
        val intent=PendingIntent.getActivity(context,ID,Intent(context,HomeActivity::class.java),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notification=Notification.Builder(context,CHANNEL).setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(AppLanguage.text(context,R.string.backup_failed)).setContentText(AppLanguage.text(context,R.string.backup_check_settings))
            .setContentIntent(intent).setAutoCancel(true).build()
        runCatching{manager.notify(ID,notification)}
    }
    fun clear(context:Context){context.getSystemService(NotificationManager::class.java).cancel(ID)}
}
