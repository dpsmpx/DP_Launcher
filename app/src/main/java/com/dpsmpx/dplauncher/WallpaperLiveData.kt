// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.SystemClock
import com.dpsmpx.dplauncher.core.SceneValueSource
import com.dpsmpx.dplauncher.core.SceneCondition
import com.dpsmpx.dplauncher.core.SceneDataSnapshot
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
    private val callbacks=java.util.concurrent.CopyOnWriteArraySet<()->Unit>()
    fun observe(callback:()->Unit){callbacks.add(callback)}
    fun unobserve(callback:()->Unit){callbacks.remove(callback)}
    fun replace(value:Snapshot?){
        if(snapshot==value)return
        snapshot=value;callbacks.forEach{it()}
    }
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
    private var cached=SceneDataSnapshot()
    private var notificationSnapshot:WallpaperNotificationData.Snapshot?=null
    fun clear(){last=-1000L;sources=emptySet();cached=SceneDataSnapshot();privateWas=false;notificationSnapshot=null}
    fun enabled(s:Set<SceneValueSource>,privateHome:Boolean):Boolean=s.any{source->
        when(source){
            SceneValueSource.TIME,SceneValueSource.TIME_SECONDS,SceneValueSource.DATE,SceneValueSource.NEXT_ALARM->prefs.getBoolean(CLOCK,false)
            SceneValueSource.BATTERY,SceneValueSource.CHARGING->prefs.getBoolean(BATTERY,false)
            SceneValueSource.NOTIFICATION_COUNT,SceneValueSource.NOTIFICATIONS->privateHome&&prefs.getBoolean(WallpaperNotificationData.KEY,false)
            SceneValueSource.TEXT->false
        }
    }
    fun read(s:Set<SceneValueSource>,privateHome:Boolean):SceneDataSnapshot{
        if(s.isEmpty()){if(sources.isNotEmpty())clear();return SceneDataSnapshot()}
        val now=SystemClock.elapsedRealtime()
        val wantPrivate=privateHome&&prefs.getBoolean(WallpaperNotificationData.KEY,false)&&
            (SceneValueSource.NOTIFICATIONS in s||SceneValueSource.NOTIFICATION_COUNT in s)
        val privateAllowed=wantPrivate&&WallpaperDataPolicy.privateAllowed(true,NotificationBadges.allowed(context),privateHome,
            runCatching{context.getSystemService(KeyguardManager::class.java).isKeyguardLocked}.getOrDefault(true))
        val notifications=if(privateAllowed)WallpaperNotificationData.snapshot else null
        if(s==sources&&privateWas==privateAllowed&&notificationSnapshot===notifications&&now-last<1000)return cached
        sources=s;privateWas=privateAllowed;last=now;notificationSnapshot=notifications
        val next=linkedMapOf<SceneValueSource,List<String>>()
        var hour:Int?=null;var percent:Int?=null;var charging:Boolean?=null
        if(prefs.getBoolean(CLOCK,false)&&(SceneValueSource.TIME in s||SceneValueSource.TIME_SECONDS in s||SceneValueSource.DATE in s)){
            val dt=LocalDateTime.now();hour=dt.hour
            if(SceneValueSource.TIME in s)next[SceneValueSource.TIME]=listOf(dt.format(time))
            if(SceneValueSource.TIME_SECONDS in s)next[SceneValueSource.TIME_SECONDS]=listOf(dt.format(seconds))
            if(SceneValueSource.DATE in s)next[SceneValueSource.DATE]=listOf(dt.format(date))
        }
        if(prefs.getBoolean(CLOCK,false)&&SceneValueSource.NEXT_ALARM in s){
            val alarm=runCatching{context.getSystemService(android.app.AlarmManager::class.java).nextAlarmClock}.getOrNull()
            val label=if(alarm!=null&&alarm.triggerTime>System.currentTimeMillis()){
                val whenText=java.time.Instant.ofEpochMilli(alarm.triggerTime).atZone(java.time.ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("EEE, dd MMM HH:mm",Locale.getDefault()))
                context.getString(R.string.wallpaper_next_alarm,whenText)
            }else context.getString(R.string.wallpaper_no_alarm)
            next[SceneValueSource.NEXT_ALARM]=listOf(label)
        }
        if(prefs.getBoolean(BATTERY,false)&&(SceneValueSource.BATTERY in s||SceneValueSource.CHARGING in s)){
            val battery=runCatching{context.registerReceiver(null,IntentFilter(Intent.ACTION_BATTERY_CHANGED))}.getOrNull()
            if(battery!=null){
                val level=battery.getIntExtra(BatteryManager.EXTRA_LEVEL,-1);val scale=battery.getIntExtra(BatteryManager.EXTRA_SCALE,-1)
                if(level>=0&&scale>0&&SceneValueSource.BATTERY in s){
                    val measured=(100L*level/scale).coerceIn(0,100).toInt();percent=measured
                    next[SceneValueSource.BATTERY]=listOf("$measured%")
                }
                if(SceneValueSource.CHARGING in s){
                    val status=battery.getIntExtra(BatteryManager.EXTRA_STATUS,-1)
                    if(status==BatteryManager.BATTERY_STATUS_CHARGING||status==BatteryManager.BATTERY_STATUS_FULL){
                        charging=true;next[SceneValueSource.CHARGING]=listOf(context.getString(R.string.wallpaper_data_charging))
                    }else if(status==BatteryManager.BATTERY_STATUS_DISCHARGING||status==BatteryManager.BATTERY_STATUS_NOT_CHARGING){
                        charging=false;next[SceneValueSource.CHARGING]=listOf(context.getString(R.string.wallpaper_data_on_battery))
                    }
                }
            }
        }
        notifications?.let{n->
            if(SceneValueSource.NOTIFICATION_COUNT in s)next[SceneValueSource.NOTIFICATION_COUNT]=listOf(n.count.toString())
            if(SceneValueSource.NOTIFICATIONS in s)next[SceneValueSource.NOTIFICATIONS]=n.lines
        }
        cached=SceneDataSnapshot(next,SceneCondition.fromInputs(hour,percent,charging,notifications?.count));return cached
    }
}
