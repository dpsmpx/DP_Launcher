// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.os.Process
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.util.concurrent.CopyOnWriteArraySet
import com.dpsmpx.dplauncher.core.NotificationProjection
import com.dpsmpx.dplauncher.core.NotificationReadOptions
import com.dpsmpx.dplauncher.core.NotificationSession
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
    /** Refresh both projections after returning from Android permission settings.
     * Called on the main thread; never starts/binds the service or requests access. */
    fun refresh(){LauncherNotificationListener.refreshConnected()}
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
    companion object{
        private val session=NotificationSession<LauncherNotificationListener>()
        private fun clearProjections(){
            NotificationBadges.replace(emptyMap())
            WallpaperNotificationData.replace(null)
        }
        internal fun refreshConnected(){
            val current=session.owner
            if(current==null)clearProjections() else current.refreshCounts()
        }
    }
    private val prefs by lazy{getSharedPreferences("ui",MODE_PRIVATE)}
    private val handler=Handler(Looper.getMainLooper())
    private var refreshQueued=false
    private val queuedRefresh=Runnable{
        refreshQueued=false
        refreshCounts()
    }
    private fun cancelQueuedRefresh(){
        if(refreshQueued){handler.removeCallbacks(queuedRefresh);refreshQueued=false}
    }
    private fun scheduleRefresh(){
        if(!session.owns(this)||refreshQueued)return
        refreshQueued=handler.post(queuedRefresh)
    }
    private val preferenceListener=SharedPreferences.OnSharedPreferenceChangeListener{_,key->
        if(key==null||key=="badgeMode"||key==WallpaperNotificationData.KEY)refreshCounts()
    }
    override fun onCreate(){super.onCreate();prefs.registerOnSharedPreferenceChangeListener(preferenceListener)}
    override fun onListenerConnected(){
        super.onListenerConnected()
        cancelQueuedRefresh()
        session.connect(this)
        clearProjections()
        refreshCounts()
    }
    override fun onListenerDisconnected(){
        cancelQueuedRefresh()
        if(session.disconnect(this))clearProjections()
        super.onListenerDisconnected()
    }
    override fun onNotificationPosted(sbn:StatusBarNotification?){scheduleRefresh()}
    override fun onNotificationRemoved(sbn:StatusBarNotification?){scheduleRefresh()}
    // Unknown or malformed preferences cannot enable a private source.
    private fun options():NotificationReadOptions{
        if(!session.owns(this)||!NotificationBadges.allowed(this))return NotificationReadOptions()
        val badges=runCatching{prefs.getString("badgeMode","OFF")}.getOrNull()
        val wallpaper=runCatching{prefs.getBoolean(WallpaperNotificationData.KEY,false)}.getOrDefault(false)
        return NotificationReadOptions.resolve(true,true,badges,wallpaper)
    }
    private data class Snapshot(val counts:Map<String,Int>,val wallpaper:WallpaperNotificationData.Snapshot?)
    private fun refreshCounts(){
        cancelQueuedRefresh()
        if(!session.owns(this))return
        val requested=options()
        if(!requested.active){clearProjections();return}
        val snapshot=runCatching{
            // A failed/null provider snapshot is unavailable, not "zero notifications".
            val active=activeNotifications ?: return@runCatching null
            val own=Process.myUserHandle()
            val ownPackage=packageName
            val projection=NotificationProjection.collect(active.asSequence(),requested.badges,requested.wallpaper,
                eligible={it.user==own&&it.packageName!=ownPackage&&it.packageName.isNotBlank()&&it.notification.flags and Notification.FLAG_GROUP_SUMMARY==0},
                packageName={it.packageName},visible={it.notification.visibility!=Notification.VISIBILITY_SECRET},timestamp={it.postTime})
            val wallpaper=if(requested.wallpaper){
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
                WallpaperNotificationData.Snapshot(projection.visibleCount,lines)
            }else null
            Snapshot(projection.counts,wallpaper)
        }.getOrNull()
        // Re-check the exact consent and owner after reading the provider.
        if(!session.owns(this))return
        if(snapshot==null||options()!=requested){clearProjections();return}
        NotificationBadges.replace(snapshot.counts)
        WallpaperNotificationData.replace(snapshot.wallpaper)
    }
    override fun onDestroy(){
        cancelQueuedRefresh()
        prefs.unregisterOnSharedPreferenceChangeListener(preferenceListener)
        if(session.disconnect(this))clearProjections()
        super.onDestroy()
    }
}
