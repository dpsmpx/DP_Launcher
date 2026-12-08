// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.dpsmpx.dplauncher.core.SceneValueSource

/** Register only while a visible scene consumes opted-in data. */
internal class WallpaperDataSignals(private val context:Context,private val changed:()->Unit){
    private val main=Handler(Looper.getMainLooper())
    private var key=0
    private var registered=false
    private val dispatch=Runnable{if(key!=0)changed()}
    private val notification:()->Unit={main.removeCallbacks(dispatch);main.post(dispatch)}
    private val receiver=object:BroadcastReceiver(){override fun onReceive(context:Context,intent:Intent){notification()}}
    fun select(sources:Set<SceneValueSource>,privateHome:Boolean,visible:Boolean){
        val prefs=DpWallpaperSettings.prefs(context)
        var next=0
        if(visible){
            if(prefs.getBoolean(WallpaperLiveData.CLOCK,false)&&sources.any{it==SceneValueSource.TIME||it==SceneValueSource.TIME_SECONDS||it==SceneValueSource.DATE||it==SceneValueSource.NEXT_ALARM})next=next or 1
            if(prefs.getBoolean(WallpaperLiveData.BATTERY,false)&&sources.any{it==SceneValueSource.BATTERY||it==SceneValueSource.CHARGING})next=next or 2
            if(privateHome&&prefs.getBoolean(WallpaperNotificationData.KEY,false)&&sources.any{it==SceneValueSource.NOTIFICATIONS||it==SceneValueSource.NOTIFICATION_COUNT})next=next or 4
        }
        if(next==key)return
        stop();key=next
        if(next and 4!=0)WallpaperNotificationData.observe(notification)
        val filter=IntentFilter()
        if(next and 1!=0){filter.addAction(Intent.ACTION_TIME_CHANGED);filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);filter.addAction(Intent.ACTION_DATE_CHANGED);filter.addAction(android.app.AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED)}
        if(next and 2!=0){filter.addAction(Intent.ACTION_BATTERY_CHANGED);filter.addAction(Intent.ACTION_POWER_CONNECTED);filter.addAction(Intent.ACTION_POWER_DISCONNECTED)}
        if(filter.countActions()>0)registered=runCatching{
            if(Build.VERSION.SDK_INT>=33)context.registerReceiver(receiver,filter,Context.RECEIVER_NOT_EXPORTED)
            else context.registerReceiver(receiver,filter)
            true
        }.getOrDefault(false)
    }
    fun stop(){
        key=0;main.removeCallbacks(dispatch);WallpaperNotificationData.unobserve(notification)
        if(registered){runCatching{context.unregisterReceiver(receiver)};registered=false}
    }
}
