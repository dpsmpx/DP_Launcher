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
import com.dpsmpx.dplauncher.core.NotificationProjection
import com.dpsmpx.dplauncher.core.WallpaperDataPolicy

/** Ephemeral package counts only. No notification text, history, networking or disk storage. */
object NotificationBadges {
    @Volatile private var counts:Map<String,Int> = emptyMap()
    private val callbacks=CopyOnWriteArraySet<()->Unit>()
    fun allowed(c:Context):Boolean=runCatching{
        val component=ComponentName(c,LauncherNotificationListener::class.java)
        if(android.os.Build.VERSION.SDK_INT>=27)c.getSystemService(NotificationManager::class.java).isNotificationListenerAccessGranted(component)
        else android.provider.Settings.Secure.getString(c.contentResolver,"enabled_notification_listeners")
            ?.split(':')?.any{ComponentName.unflattenFromString(it)==component}==true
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
        if(key=="badgeMode"||key==WallpaperNotificationData.KEY)refreshCounts()
    }
    override fun onCreate(){super.onCreate();prefs.registerOnSharedPreferenceChangeListener(preferenceListener)}
    override fun onListenerConnected(){super.onListenerConnected();connected=true;refreshCounts()}
    override fun onListenerDisconnected(){connected=false;NotificationBadges.replace(emptyMap());WallpaperNotificationData.replace(null);super.onListenerDisconnected()}
    override fun onNotificationPosted(sbn:StatusBarNotification?){refreshCounts()}
    override fun onNotificationRemoved(sbn:StatusBarNotification?){refreshCounts()}
    private fun refreshCounts(){
        val badges=prefs.getString("badgeMode","OFF")!="OFF"
        val wallpaper=prefs.getBoolean(WallpaperNotificationData.KEY,false)
        if(!connected||(!badges&&!wallpaper)||!NotificationBadges.allowed(this)){
            NotificationBadges.replace(emptyMap());WallpaperNotificationData.replace(null);return
        }
        val own=Process.myUserHandle()
        val ownPackage=packageName
        val active=runCatching{activeNotifications.orEmpty()}.getOrNull()
        if(active==null){
            NotificationBadges.replace(emptyMap());WallpaperNotificationData.replace(null);return
        }
        val projection=NotificationProjection.collect(active.asSequence(),badges,wallpaper,
            eligible={it.user==own&&it.packageName!=ownPackage&&it.notification.flags and Notification.FLAG_GROUP_SUMMARY==0},
            packageName={it.packageName},visible={it.notification.visibility!=Notification.VISIBILITY_SECRET},timestamp={it.postTime})
        NotificationBadges.replace(projection.counts)
        if(wallpaper){
            // Cache public application labels only within this refresh; never
            // retain titles or StatusBarNotification objects across refreshes.
            val labels=HashMap<String,String>()
            val pm=packageManager
            val lines=projection.recent.map{
                val app=labels.getOrPut(it.packageName){
                    WallpaperDataPolicy.safeText(runCatching{pm.getApplicationLabel(pm.getApplicationInfo(it.packageName,0)).toString()}
                        .getOrDefault(it.packageName),32)
                }
                val title=it.notification.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
                WallpaperDataPolicy.safeText(app+(if(title.isBlank())"" else ": "+WallpaperDataPolicy.safeText(title,64)))
            }
            WallpaperNotificationData.replace(WallpaperNotificationData.Snapshot(projection.visibleCount,lines))
        }else WallpaperNotificationData.replace(null)
    }
    override fun onDestroy(){
        connected=false;prefs.unregisterOnSharedPreferenceChangeListener(preferenceListener)
        NotificationBadges.replace(emptyMap());WallpaperNotificationData.replace(null);super.onDestroy()
    }
}
