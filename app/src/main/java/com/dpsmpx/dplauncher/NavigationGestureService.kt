// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.PowerManager
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.WindowInsets
import android.view.accessibility.AccessibilityEvent
import android.widget.FrameLayout
import com.dpsmpx.dplauncher.core.NavAction
import com.dpsmpx.dplauncher.core.NavEdge
import com.dpsmpx.dplauncher.core.NavGesture

/** Separate local preferences: never enable a global input service by importing a backup. */
internal object NavigationPrefs {
    fun prefs(context:Context)=context.getSharedPreferences("navigation_gestures",Context.MODE_PRIVATE)
    fun enabled(context:Context)=prefs(context).getBoolean("enabled",false)
    fun setEnabled(context:Context,value:Boolean){prefs(context).edit().putBoolean("enabled",value).apply()}
    fun refreshTile(context:Context){
        runCatching{TileService.requestListeningState(context,ComponentName(context,NavigationGestureTile::class.java))}
    }
    fun width(context:Context)=prefs(context).getInt("edgeDp",14).coerceIn(8,24)
    fun threshold(context:Context)=prefs(context).getInt("thresholdDp",44).coerceIn(32,64)
}

/** Receives only touches starting in three small, explicit navigation strips.
 * No window content, keyboard events, gesture injection, or accessibility event subscription.
 */
class NavigationGestureService:AccessibilityService(){
    private val config by lazy{NavigationPrefs.prefs(this)}
    private val wm by lazy{getSystemService(WindowManager::class.java)}
    private val keyguard by lazy{getSystemService(KeyguardManager::class.java)}
    private val power by lazy{getSystemService(PowerManager::class.java)}
    private val strips=linkedMapOf<NavEdge,View>()
    private var registered=false
    private val listener=SharedPreferences.OnSharedPreferenceChangeListener{_,key->
        // Haptic feedback is read at dispatch; changing it must not cancel an ongoing swipe.
        if(key!="haptic")refresh()
        if(key=="enabled")NavigationPrefs.refreshTile(this)
    }
    private val screen=object:BroadcastReceiver(){
        override fun onReceive(context:Context?,intent:Intent?){
            if(intent?.action==Intent.ACTION_SCREEN_OFF)removeStrips() else refresh()
        }
    }
    override fun onServiceConnected(){
        super.onServiceConnected()
        connected=true
        config.registerOnSharedPreferenceChangeListener(listener)
        if(!registered){
            val filter=IntentFilter().apply{
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            }
            if(Build.VERSION.SDK_INT>=33)registerReceiver(screen,filter,Context.RECEIVER_NOT_EXPORTED)
            else registerReceiver(screen,filter)
            registered=true
        }
        refresh()
        NavigationPrefs.refreshTile(this)
    }
    override fun onAccessibilityEvent(event:AccessibilityEvent?){ /* intentionally unused */ }
    override fun onInterrupt(){
        // Android asks to interrupt feedback, not to permanently disable navigation.
        refresh()
    }
    override fun onConfigurationChanged(newConfig:Configuration){super.onConfigurationChanged(newConfig);refresh()}
    override fun onUnbind(intent:Intent?):Boolean{cleanup();return super.onUnbind(intent)}
    override fun onDestroy(){cleanup();super.onDestroy()}
    private fun cleanup(){
        connected=false
        config.unregisterOnSharedPreferenceChangeListener(listener)
        if(registered){unregisterReceiver(screen);registered=false}
        removeStrips()
        NavigationPrefs.refreshTile(this)
    }
    private fun removeStrips(){
        val old=strips.values.toList()
        strips.clear()
        attachedZoneCount=0
        zoneBounds=emptyMap()
        for(view in old)runCatching{wm.removeViewImmediate(view)}
    }
    private fun usable()=NavigationPrefs.enabled(this)&&power.isInteractive&&!keyguard.isKeyguardLocked
    private fun dp(value:Int)=(value*resources.displayMetrics.density+0.5f).toInt().coerceAtLeast(1)
    private fun refresh(){
        removeStrips()
        if(!connected||!usable())return
        // Avoid status bar, bottom corners and native navigation controls.
        val height=(resources.displayMetrics.heightPixels*0.68f).toInt().coerceAtLeast(dp(48))
        val edge=dp(NavigationPrefs.width(this))
        try{
            addStrip(NavEdge.LEFT,edge,height,Gravity.LEFT or Gravity.CENTER_VERTICAL)
            addStrip(NavEdge.RIGHT,edge,height,Gravity.RIGHT or Gravity.CENTER_VERTICAL)
            addStrip(NavEdge.BOTTOM,dp(180).coerceAtMost(resources.displayMetrics.widthPixels/2),dp(28),Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
            updateAttachedCount()
        }catch(e:RuntimeException){
            removeStrips()
            android.util.Log.w("DPNavigation","Navigation overlay unavailable",e)
        }
    }
    private fun updateAttachedCount(){
        attachedZoneCount=strips.values.count{it.isAttachedToWindow}
        // Screen coordinates describe only our own overlay windows, never other applications.
        zoneBounds=strips.mapNotNull{(edge,view)->
            if(!view.isAttachedToWindow||view.width<=0||view.height<=0)null
            else{
                val xy=IntArray(2);view.getLocationOnScreen(xy)
                edge to Rect(xy[0],xy[1],xy[0]+view.width,xy[1]+view.height)
            }
        }.toMap()
    }
    private fun addStrip(edge:NavEdge,width:Int,height:Int,gravity:Int){
        val view=FrameLayout(this).apply{
            importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            if(edge==NavEdge.BOTTOM&&config.getBoolean("indicator",true)){
                addView(View(this@NavigationGestureService).apply{
                    background=GradientDrawable().apply{
                        setColor(Color.argb(190,230,230,230));cornerRadius=dp(3).toFloat()
                        setStroke(dp(1),Color.argb(180,45,45,45))
                    }
                },FrameLayout.LayoutParams(dp(88),dp(4),Gravity.CENTER))
            }
        }
        val gesture=NavGesture(edge,NavigationPrefs.threshold(this).toFloat())
        var pointer=-1
        val density=resources.displayMetrics.density
        view.setOnTouchListener{v,event->
            when(event.actionMasked){
                MotionEvent.ACTION_DOWN->{
                    pointer=if(usable())event.getPointerId(0) else -1
                    if(pointer>=0)gesture.down(event.rawX/density,event.rawY/density)
                    else gesture.cancel()
                }
                MotionEvent.ACTION_MOVE->if(pointer>=0&&event.pointerCount==1&&event.getPointerId(0)==pointer){
                    gesture.move(event.rawX/density,event.rawY/density,event.eventTime)
                }else{pointer=-1;gesture.cancel()}
                MotionEvent.ACTION_UP->{
                    val action=if(pointer>=0&&event.getPointerId(0)==pointer&&usable())
                        gesture.up(event.rawX/density,event.rawY/density,event.eventTime) else null
                    pointer=-1;gesture.cancel()
                    val global=when(action){
                        NavAction.BACK->GLOBAL_ACTION_BACK
                        NavAction.HOME->GLOBAL_ACTION_HOME
                        NavAction.RECENTS->GLOBAL_ACTION_RECENTS
                        null->null
                    }
                    if(global!=null){
                        val accepted=performGlobalAction(global)
                        lastAction=action
                        lastActionAccepted=accepted
                        actionSequence++
                        if(accepted&&config.getBoolean("haptic",true))v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    }
                }
                MotionEvent.ACTION_CANCEL,MotionEvent.ACTION_POINTER_DOWN,MotionEvent.ACTION_POINTER_UP->{pointer=-1;gesture.cancel()}
            }
            true
        }
        val params=WindowManager.LayoutParams(width.coerceAtLeast(1),height,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM,PixelFormat.TRANSLUCENT).apply{
            this.gravity=gravity
            if(edge==NavEdge.BOTTOM){
                // Keep the handle clear of the mandatory SystemUI navigation strip.
                y=dp(8)
                if(Build.VERSION.SDK_INT>=30){
                    setFitInsetsTypes(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.mandatorySystemGestures())
                    setFitInsetsIgnoringVisibility(true)
                }
            }
            title="DP Navigation "+edge.name
        }
        view.addOnAttachStateChangeListener(object:View.OnAttachStateChangeListener{
            override fun onViewAttachedToWindow(v:View){updateAttachedCount()}
            override fun onViewDetachedFromWindow(v:View){updateAttachedCount()}
        })
        view.addOnLayoutChangeListener{_,_,_,_,_,_,_,_,_->updateAttachedCount()}
        strips[edge]=view
        wm.addView(view,params)
    }
    companion object{
        var connected=false;private set
        internal var attachedZoneCount=0;private set
        internal var zoneBounds:Map<NavEdge,Rect> = emptyMap();private set
        internal var lastAction:NavAction?=null;private set
        internal var lastActionAccepted=false;private set
        internal var actionSequence=0L;private set
        val active:Boolean get()=connected&&attachedZoneCount==3
    }
}

/** User-added Quick Settings tile; never enables the Android service on its own. */
class NavigationGestureTile:TileService(){
    private var listening=false
    private val listener=SharedPreferences.OnSharedPreferenceChangeListener{_,key->
        if(key=="enabled"&&listening)updateTile()
    }
    override fun onStartListening(){
        super.onStartListening()
        if(!listening){listening=true;NavigationPrefs.prefs(this).registerOnSharedPreferenceChangeListener(listener)}
        updateTile()
    }
    override fun onStopListening(){
        stopObserving()
        super.onStopListening()
    }
    override fun onDestroy(){
        stopObserving()
        super.onDestroy()
    }
    private fun stopObserving(){
        if(listening){listening=false;NavigationPrefs.prefs(this).unregisterOnSharedPreferenceChangeListener(listener)}
    }
    override fun onClick(){
        super.onClick()
        if(NavigationGestureService.connected){
            NavigationPrefs.setEnabled(this,!NavigationPrefs.enabled(this))
            updateTile()
        }else{
            // The service must be explicitly enabled by the user in Android Settings.
            updateTile()
        }
    }
    private fun updateTile(){
        qsTile?.apply{
            state=if(!NavigationGestureService.connected)Tile.STATE_UNAVAILABLE
                else if(NavigationPrefs.enabled(this@NavigationGestureTile))Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            label=getString(R.string.nav_title)
            updateTile()
        }
    }
}
