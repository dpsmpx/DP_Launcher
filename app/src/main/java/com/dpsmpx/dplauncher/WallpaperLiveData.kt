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
import com.dpsmpx.dplauncher.core.WallpaperPublicSample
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
    private var clockWas=false
    private var batteryWas=false
    private var cached=SceneDataSnapshot()
    private var notificationSnapshot:WallpaperNotificationData.Snapshot?=null
    private data class BatterySample(val percent:Int?,val charging:Boolean?)
    private data class AlarmSample(val trigger:Long,val label:String)
    private val batterySample=WallpaperPublicSample<BatterySample>()
    private val alarmSample=WallpaperPublicSample<AlarmSample>()
    private val batteryFilter=IntentFilter(Intent.ACTION_BATTERY_CHANGED)
    fun clear(){
        last=-1000L;sources=emptySet();cached=SceneDataSnapshot()
        privateWas=false;clockWas=false;batteryWas=false;notificationSnapshot=null
        batterySample.clear();alarmSample.clear()
    }
    private fun wantsClock(s:Set<SceneValueSource>)=WallpaperDataPolicy.clock(s)&&prefs.getBoolean(CLOCK,false)
    private fun wantsBattery(s:Set<SceneValueSource>)=WallpaperDataPolicy.battery(s)&&prefs.getBoolean(BATTERY,false)
    private fun wantsPrivate(s:Set<SceneValueSource>,privateHome:Boolean)=privateHome&&WallpaperDataPolicy.notifications(s)&&prefs.getBoolean(WallpaperNotificationData.KEY,false)
    fun enabled(s:Set<SceneValueSource>,privateHome:Boolean)=wantsClock(s)||wantsBattery(s)||wantsPrivate(s,privateHome)
    private fun sampleBattery():BatterySample?{
        val battery=runCatching{context.registerReceiver(null,batteryFilter)}.getOrNull() ?: return null
        val level=battery.getIntExtra(BatteryManager.EXTRA_LEVEL,-1);val scale=battery.getIntExtra(BatteryManager.EXTRA_SCALE,-1)
        val percent=if(level>=0&&scale>0)(100L*level/scale).coerceIn(0,100).toInt() else null
        val charging=when(battery.getIntExtra(BatteryManager.EXTRA_STATUS,-1)){
            BatteryManager.BATTERY_STATUS_CHARGING,BatteryManager.BATTERY_STATUS_FULL->true
            BatteryManager.BATTERY_STATUS_DISCHARGING,BatteryManager.BATTERY_STATUS_NOT_CHARGING->false
            else->null
        }
        return BatterySample(percent,charging)
    }
    private fun sampleAlarm():AlarmSample?{
        val result=runCatching{context.getSystemService(android.app.AlarmManager::class.java).nextAlarmClock}
        if(result.isFailure)return null
        val alarm=result.getOrNull()
        if(alarm==null||alarm.triggerTime<=System.currentTimeMillis())return AlarmSample(0L,context.getString(R.string.wallpaper_no_alarm))
        val whenText=java.time.Instant.ofEpochMilli(alarm.triggerTime).atZone(java.time.ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("EEE, dd MMM HH:mm",Locale.getDefault()))
        return AlarmSample(alarm.triggerTime,context.getString(R.string.wallpaper_next_alarm,whenText))
    }
    fun read(s:Set<SceneValueSource>,privateHome:Boolean):SceneDataSnapshot{
        if(s.isEmpty()){if(sources.isNotEmpty())clear();return cached}
        val now=SystemClock.elapsedRealtime()
        val clock=wantsClock(s)
        val battery=wantsBattery(s)
        if(!clock||SceneValueSource.NEXT_ALARM !in s)alarmSample.clear()
        if(!battery)batterySample.clear()
        // Check private permission and keyguard on every read. No TTL for consent.
        val privateAllowed=wantsPrivate(s,privateHome)&&NotificationBadges.allowed(context)&&
            !runCatching{context.getSystemService(KeyguardManager::class.java).isKeyguardLocked}.getOrDefault(true)
        val notifications=if(privateAllowed)WallpaperNotificationData.snapshot else null
        if(s==sources&&clockWas==clock&&batteryWas==battery&&privateWas==privateAllowed&&notificationSnapshot===notifications&&now-last in 0 until 1000)return cached
        sources=s;clockWas=clock;batteryWas=battery;privateWas=privateAllowed;last=now;notificationSnapshot=notifications
        val next=linkedMapOf<SceneValueSource,List<String>>()
        var hour:Int?=null;var percent:Int?=null;var charging:Boolean?=null
        if(clock&&(SceneValueSource.TIME in s||SceneValueSource.TIME_SECONDS in s||SceneValueSource.DATE in s)){
            val dt=LocalDateTime.now();hour=dt.hour
            if(SceneValueSource.TIME in s)next[SceneValueSource.TIME]=listOf(dt.format(time))
            if(SceneValueSource.TIME_SECONDS in s)next[SceneValueSource.TIME_SECONDS]=listOf(dt.format(seconds))
            if(SceneValueSource.DATE in s)next[SceneValueSource.DATE]=listOf(dt.format(date))
        }
        if(clock&&SceneValueSource.NEXT_ALARM in s){
            var alarm=alarmSample.get(now,::sampleAlarm)
            // Do not display an expired alarm while waiting for the next signal.
            if(alarm!=null&&alarm.trigger>0&&alarm.trigger<=System.currentTimeMillis()){
                alarmSample.clear();alarm=alarmSample.get(now,::sampleAlarm)
            }
            next[SceneValueSource.NEXT_ALARM]=listOf(alarm?.label ?: context.getString(R.string.wallpaper_no_alarm))
        }
        if(battery){
            batterySample.get(now,::sampleBattery)?.let{sample->
                if(SceneValueSource.BATTERY in s){
                    percent=sample.percent
                    sample.percent?.let{next[SceneValueSource.BATTERY]=listOf("$it%")}
                }
                if(SceneValueSource.CHARGING in s){
                    charging=sample.charging
                    sample.charging?.let{next[SceneValueSource.CHARGING]=listOf(context.getString(
                        if(it)R.string.wallpaper_data_charging else R.string.wallpaper_data_on_battery))}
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
