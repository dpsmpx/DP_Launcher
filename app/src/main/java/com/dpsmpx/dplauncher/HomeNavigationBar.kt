// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import com.dpsmpx.dplauncher.core.HomeNavigationPolicy

/** Read-only platform hint. The numeric mode is not a public Android contract:
 * absent, denied and unknown values all retain the native navigation bar. */
internal object NavigationSystemMode{
    const val KEY="navigation_mode"
    fun read(context:Context):Int?=
        if(Build.VERSION.SDK_INT<29)null else runCatching{
            Settings.Secure.getString(context.contentResolver,KEY)?.toIntOrNull()
        }.getOrNull()
}

/** Only the HOME Activity's own window. Never writes system settings or hides
 * the native fallback while the DP recognizer is paused, locked or incomplete. */
@Suppress("DEPRECATION")
internal class HomeNavigationBar(private val activity:Activity,private val desktop:()->Boolean,
    private val mode:()->Int?={NavigationSystemMode.read(activity)}){
    private val handler=Handler(Looper.getMainLooper())
    private var prefs:SharedPreferences?=null
    private var resumed=false
    private var hiddenByUs=false
    private var oldBehavior:Int?=null
    private var oldLegacyBits=0
    private var registeredWallpaper=false
    private var registeredMode=false
    private var observingPlatform=false
    private var controller:WindowInsetsController?=null
    private val legacyMask=View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
    private val settled=Runnable{sync(force=true)}
    private val readyObserver:()->Unit={sync()}
    private val preferenceObserver=SharedPreferences.OnSharedPreferenceChangeListener{_,key->
        if(key==null||key=="hideHomeSystemBar")sync()
    }
    private val modeObserver=object:ContentObserver(handler){
        override fun onChange(selfChange:Boolean){sync(force=true)}
    }
    private val wallpaper=object:BroadcastReceiver(){
        override fun onReceive(context:Context?,intent:Intent?){
            if(intent?.action!=Intent.ACTION_WALLPAPER_CHANGED||!resumed)return
            sync(force=true)
            handler.removeCallbacks(settled)
            handler.postDelayed(settled,350)
        }
    }
    private val controllable=if(Build.VERSION.SDK_INT>=30)
        WindowInsetsController.OnControllableInsetsChangedListener{_,types->
            if(types and WindowInsets.Type.navigationBars()!=0&&resumed){
                handler.removeCallbacks(settled);handler.post(settled)
            }
        } else null
    fun resume(){
        if(Build.VERSION.SDK_INT<29)return
        if(!resumed){
            resumed=true
            NavigationGestureService.observeHomeReadiness(readyObserver)
        }
        sync(force=true)
    }
    private fun observePlatform(wanted:Boolean){
        if(observingPlatform==wanted)return
        observingPlatform=wanted
        if(wanted){
            registeredMode=runCatching{
                activity.contentResolver.registerContentObserver(Settings.Secure.getUriFor(NavigationSystemMode.KEY),false,modeObserver)
            }.isSuccess
            registeredWallpaper=runCatching{
                val filter=IntentFilter(Intent.ACTION_WALLPAPER_CHANGED)
                if(Build.VERSION.SDK_INT>=33)activity.registerReceiver(wallpaper,filter,Context.RECEIVER_NOT_EXPORTED)
                else activity.registerReceiver(wallpaper,filter)
            }.isSuccess
        }else{
            handler.removeCallbacks(settled)
            if(registeredMode){activity.contentResolver.unregisterContentObserver(modeObserver);registeredMode=false}
            if(registeredWallpaper){activity.unregisterReceiver(wallpaper);registeredWallpaper=false}
            if(Build.VERSION.SDK_INT>=30){
                controllable?.let{controller?.removeOnControllableInsetsChangedListener(it)}
                controller=null
            }
        }
    }
    fun pause(){
        if(!resumed)return
        resumed=false
        NavigationGestureService.removeHomeObserver(readyObserver)
        sync()
    }
    fun sync(force:Boolean=false){
        if(Build.VERSION.SDK_INT<29)return
        // Observe service readiness even when disconnected, but avoid loading
        // navigation_gestures.xml or waiting on its disk read on ordinary HOME.
        val available=resumed&&NavigationGestureService.homeNavigationReady()
        if(available&&prefs==null){
            prefs=NavigationPrefs.prefs(activity)
            prefs?.registerOnSharedPreferenceChangeListener(preferenceObserver)
        }else if(!available&&prefs!=null){
            prefs?.unregisterOnSharedPreferenceChangeListener(preferenceObserver)
            prefs=null
        }
        val preferred=prefs?.getBoolean("hideHomeSystemBar",true)==true
        val ready=available&&preferred
        observePlatform(ready)
        // The default (no active DP service) must not even obtain a controller
        // or query the OEM setting during ordinary HOME startup/layout.
        if(!ready&&!hiddenByUs)return
        val decor=activity.window.decorView
        if(Build.VERSION.SDK_INT>=30&&ready&&decor.isAttachedToWindow){
            val next=decor.windowInsetsController
            if(next!==controller){
                controllable?.let{controller?.removeOnControllableInsetsChangedListener(it)}
                controller=next
                controllable?.let{next?.addOnControllableInsetsChangedListener(it)}
            }
        }
        val want=HomeNavigationPolicy.hide(preferred,if(ready)mode() else null,
            ready,resumed,activity.hasWindowFocus(),
            desktop(),activity.isInMultiWindowMode)
        if(want==hiddenByUs&&(!want||!force))return
        if(!decor.isAttachedToWindow){if(!want)hiddenByUs=false;return}
        if(Build.VERSION.SDK_INT>=30){
            val insets=decor.windowInsetsController ?: return
            if(want){
                if(!hiddenByUs)oldBehavior=insets.systemBarsBehavior
                insets.systemBarsBehavior=WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                insets.hide(WindowInsets.Type.navigationBars())
            }else{
                insets.show(WindowInsets.Type.navigationBars())
                oldBehavior?.let{insets.systemBarsBehavior=it}
                oldBehavior=null
            }
        }else{
            val flags=decor.systemUiVisibility
            if(want){
                if(!hiddenByUs)oldLegacyBits=flags and legacyMask
                decor.systemUiVisibility=flags or legacyMask
            }else decor.systemUiVisibility=(flags and legacyMask.inv()) or oldLegacyBits
        }
        hiddenByUs=want
    }
}
