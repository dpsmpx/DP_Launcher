// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.SystemClock
import com.dpsmpx.dplauncher.core.SceneValueSource
import com.dpsmpx.dplauncher.core.WallpaperDataPolicy
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Only live, opt-in information. Never persisted, exported or sent to a network. */
internal object WallpaperNotificationData{
    const val KEY="dpWallpaperDataNotifications"
    data class Snapshot(val count:Int,val lines:List<String>)
    @Volatile var snapshot:Snapshot?=null
        private set
    fun replace(value:Snapshot?){snapshot=value}
}
internal class WallpaperLiveData(private val context:Context){
    companion object{
        const val CLOCK="dpWallpaperDataClock"
        const val BATTERY="dpWallpaperDataBattery"
        private val time=DateTimeFormatter.ofPattern("HH:mm",Locale.ROOT)
        private val seconds=DateTimeFormatter.ofPattern("HH:mm:ss",Locale.ROOT)
        private val date=DateTimeFormatter.ofPattern("yyyy-MM-dd",Locale.ROOT)
    }
    private val prefs=DpWallpaperSettings.prefs(context)
    private var last=-1000L
    private var sources=emptySet<SceneValueSource>()
    private var privateWas=false
    private var cached=emptyMap<SceneValueSource,List<String>>()
    fun clear(){last=-1000L;sources=emptySet();cached=emptyMap();privateWas=false}
    fun enabled(s:Set<SceneValueSource>,privateHome:Boolean):Boolean=s.any{source->
        when(source){
            SceneValueSource.TIME,SceneValueSource.TIME_SECONDS,SceneValueSource.DATE->prefs.getBoolean(CLOCK,false)
            SceneValueSource.BATTERY,SceneValueSource.CHARGING->prefs.getBoolean(BATTERY,false)
            SceneValueSource.NOTIFICATION_COUNT,SceneValueSource.NOTIFICATIONS->privateHome&&prefs.getBoolean(WallpaperNotificationData.KEY,false)
        }
    }
    fun read(s:Set<SceneValueSource>,privateHome:Boolean):Map<SceneValueSource,List<String>>{
        if(s.isEmpty()){if(cached.isNotEmpty())clear();return emptyMap()}
        val now=SystemClock.elapsedRealtime()
        val wantPrivate=privateHome&&prefs.getBoolean(WallpaperNotificationData.KEY,false)&&
            (SceneValueSource.NOTIFICATIONS in s||SceneValueSource.NOTIFICATION_COUNT in s)
        val privateAllowed=wantPrivate&&WallpaperDataPolicy.privateAllowed(true,NotificationBadges.allowed(context),privateHome,
            runCatching{context.getSystemService(KeyguardManager::class.java).isKeyguardLocked}.getOrDefault(true))
        if(s==sources&&privateWas==privateAllowed&&now-last<1000)return cached
        sources=s;privateWas=privateAllowed;last=now
        val next=linkedMapOf<SceneValueSource,List<String>>()
        if(prefs.getBoolean(CLOCK,false)){
            val dt=LocalDateTime.now()
            if(SceneValueSource.TIME in s)next[SceneValueSource.TIME]=listOf(dt.format(time))
            if(SceneValueSource.TIME_SECONDS in s)next[SceneValueSource.TIME_SECONDS]=listOf(dt.format(seconds))
            if(SceneValueSource.DATE in s)next[SceneValueSource.DATE]=listOf(dt.format(date))
        }
        if(prefs.getBoolean(BATTERY,false)&&(SceneValueSource.BATTERY in s||SceneValueSource.CHARGING in s)){
            val battery=runCatching{context.registerReceiver(null,IntentFilter(Intent.ACTION_BATTERY_CHANGED))}.getOrNull()
            if(battery!=null){
                val level=battery.getIntExtra(BatteryManager.EXTRA_LEVEL,-1);val scale=battery.getIntExtra(BatteryManager.EXTRA_SCALE,-1)
                if(level>=0&&scale>0&&SceneValueSource.BATTERY in s)next[SceneValueSource.BATTERY]=listOf("${(100L*level/scale).coerceIn(0,100)}%")
                if(SceneValueSource.CHARGING in s){
                    val status=battery.getIntExtra(BatteryManager.EXTRA_STATUS,-1)
                    if(status==BatteryManager.BATTERY_STATUS_CHARGING||status==BatteryManager.BATTERY_STATUS_FULL)
                        next[SceneValueSource.CHARGING]=listOf(context.getString(R.string.wallpaper_data_charging))
                    else if(status==BatteryManager.BATTERY_STATUS_DISCHARGING||status==BatteryManager.BATTERY_STATUS_NOT_CHARGING)
                        next[SceneValueSource.CHARGING]=listOf(context.getString(R.string.wallpaper_data_on_battery))
                }
            }
        }
        if(privateAllowed)WallpaperNotificationData.snapshot?.let{n->
            if(SceneValueSource.NOTIFICATION_COUNT in s)next[SceneValueSource.NOTIFICATION_COUNT]=listOf(n.count.toString())
            if(SceneValueSource.NOTIFICATIONS in s)next[SceneValueSource.NOTIFICATIONS]=n.lines
        }
        cached=next;return cached
    }
}
