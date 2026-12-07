// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.os.Process
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.util.concurrent.CopyOnWriteArraySet

/** Ephemeral package counts only. No notification text, history, networking or disk storage. */
object NotificationBadges {
    @Volatile private var counts:Map<String,Int> = emptyMap()
    private val callbacks=CopyOnWriteArraySet<()->Unit>()
    fun allowed(c:Context):Boolean=runCatching{
        c.getSystemService(NotificationManager::class.java).isNotificationListenerAccessGranted(ComponentName(c,LauncherNotificationListener::class.java))
    }.getOrDefault(false)
    fun count(id:String):Int=counts[id] ?: 0
    fun observe(callback:()->Unit){callbacks.add(callback)}
    fun unobserve(callback:()->Unit){callbacks.remove(callback)}
    fun replace(next:Map<String,Int>){
        if(counts==next)return
        counts=next.toMap()
        callbacks.forEach{it()}
    }
}
class LauncherNotificationListener:NotificationListenerService(){
    private val prefs by lazy{getSharedPreferences("ui",MODE_PRIVATE)}
    private var connected=false
    private val preferenceListener=SharedPreferences.OnSharedPreferenceChangeListener{_,key->
        if(key=="badgeMode")refreshCounts()
    }
    override fun onCreate(){super.onCreate();prefs.registerOnSharedPreferenceChangeListener(preferenceListener)}
    override fun onListenerConnected(){super.onListenerConnected();connected=true;refreshCounts()}
    override fun onListenerDisconnected(){connected=false;NotificationBadges.replace(emptyMap());super.onListenerDisconnected()}
    override fun onNotificationPosted(sbn:StatusBarNotification?){refreshCounts()}
    override fun onNotificationRemoved(sbn:StatusBarNotification?){refreshCounts()}
    private fun refreshCounts(){
        if(!connected||prefs.getString("badgeMode","OFF")=="OFF"||!NotificationBadges.allowed(this)){
            NotificationBadges.replace(emptyMap());return
        }
        val next=runCatching{
            activeNotifications.orEmpty().asSequence().filter{
                it.user==Process.myUserHandle()&&it.packageName!=packageName&&it.notification.flags and Notification.FLAG_GROUP_SUMMARY==0
            }.groupingBy{"app:"+it.packageName}.eachCount()
        }.getOrDefault(emptyMap())
        NotificationBadges.replace(next)
    }
    override fun onDestroy(){
        connected=false;prefs.unregisterOnSharedPreferenceChangeListener(preferenceListener)
        NotificationBadges.replace(emptyMap());super.onDestroy()
    }
}
