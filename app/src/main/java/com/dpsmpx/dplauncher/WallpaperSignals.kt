// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager

internal class WallpaperSignals(private val context:Context,private val changed:()->Unit){
    private val prefs=DpWallpaperSettings.prefs(context)
    private val handler=Handler(Looper.getMainLooper())
    private var registered=false
    private val dispatch=Runnable{if(registered)changed()}
    private val listener=SharedPreferences.OnSharedPreferenceChangeListener{_,key->
        if(registered&&DpWallpaperSettings.relevant(key)){
            handler.removeCallbacks(dispatch);handler.post(dispatch)
        }
    }
    private val receiver=object:BroadcastReceiver(){
        override fun onReceive(context:Context,intent:Intent){
            // Screen-off/power changes stop media immediately rather than
            // waiting for an already queued preference refresh.
            handler.removeCallbacks(dispatch)
            if(registered)changed()
        }
    }
    fun start(){
        if(registered)return
        prefs.registerOnSharedPreferenceChangeListener(listener)
        val filter=IntentFilter().apply{addAction(Intent.ACTION_SCREEN_ON);addAction(Intent.ACTION_SCREEN_OFF);addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)}
        try{
            if(Build.VERSION.SDK_INT>=33)context.registerReceiver(receiver,filter,Context.RECEIVER_NOT_EXPORTED)
            else context.registerReceiver(receiver,filter)
            registered=true
        }catch(e:Exception){prefs.unregisterOnSharedPreferenceChangeListener(listener)}
    }
    fun stop(){
        if(!registered)return
        registered=false;handler.removeCallbacks(dispatch);prefs.unregisterOnSharedPreferenceChangeListener(listener)
        runCatching{context.unregisterReceiver(receiver)}
    }
}
