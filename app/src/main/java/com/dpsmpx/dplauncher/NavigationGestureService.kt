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
import android.graphics.Point
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.view.Display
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
        NavigationGestureTile.refreshListeningTile()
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
    private var displayRegistered=false
    private var screenAllowed=false
    private val displayManager by lazy{getSystemService(DisplayManager::class.java)}
    private val handler=Handler(Looper.getMainLooper())
    private data class Geometry(val width:Int,val height:Int,val density:Float,
        val rotation:Int,val edgeDp:Int,val thresholdDp:Int,val indicator:Boolean)
    private var applied:Geometry?=null
    private val displayListener=object:DisplayManager.DisplayListener{
        override fun onDisplayAdded(displayId:Int){}
        override fun onDisplayRemoved(displayId:Int){if(displayId==Display.DEFAULT_DISPLAY)removeStrips()}
        override fun onDisplayChanged(displayId:Int){if(displayId==Display.DEFAULT_DISPLAY)refreshAfterGeometryChange()}
    }
    private val retry=Runnable{refresh()}
    private val listener=SharedPreferences.OnSharedPreferenceChangeListener{_,key->
        // Haptic and unrelated preferences must not cancel an ongoing swipe.
        if(key==null||key in setOf("enabled","edgeDp","thresholdDp","indicator"))refresh()
        if(key==null||key=="enabled")NavigationPrefs.refreshTile(this)
    }
    private val screen=object:BroadcastReceiver(){
        override fun onReceive(context:Context?,intent:Intent?){
            handler.removeCallbacks(retry)
            when(intent?.action){
                Intent.ACTION_SCREEN_OFF->{screenAllowed=false;removeStrips()}
                Intent.ACTION_SCREEN_ON,Intent.ACTION_USER_PRESENT->{
                    screenAllowed=true;refresh()
                    // Screen and keyguard state may settle just after the broadcast.
                    handler.postDelayed(retry,250)
                }
            }
        }
    }
    override fun onServiceConnected(){
        super.onServiceConnected()
        owner=this
        connected=true
        screenAllowed=power.isInteractive
        if(!registered){
            config.registerOnSharedPreferenceChangeListener(listener)
            val filter=IntentFilter().apply{
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            }
            if(Build.VERSION.SDK_INT>=33)registerReceiver(screen,filter,Context.RECEIVER_NOT_EXPORTED)
            else registerReceiver(screen,filter)
            registered=true
        }
        if(!displayRegistered){
            displayManager.registerDisplayListener(displayListener,handler)
            displayRegistered=true
        }
        refresh()
        NavigationPrefs.refreshTile(this)
    }
    override fun onAccessibilityEvent(event:AccessibilityEvent?){ /* intentionally unused */ }
    override fun onInterrupt(){
        // Android asks to interrupt feedback, not to permanently disable navigation.
        refresh(force=true)
    }
    private fun refreshAfterGeometryChange(){
        refresh()
        handler.removeCallbacks(retry)
        handler.postDelayed(retry,300)
    }
    override fun onConfigurationChanged(newConfig:Configuration){super.onConfigurationChanged(newConfig);refreshAfterGeometryChange()}
    override fun onUnbind(intent:Intent?):Boolean{cleanup();return super.onUnbind(intent)}
    override fun onDestroy(){cleanup();super.onDestroy()}
    private fun cleanup(){
        screenAllowed=false
        handler.removeCallbacks(retry)
        if(displayRegistered){displayManager.unregisterDisplayListener(displayListener);displayRegistered=false}
        if(registered){
            config.unregisterOnSharedPreferenceChangeListener(listener)
            unregisterReceiver(screen);registered=false
        }
        if(owner===this)connected=false
        removeStrips()
        if(owner===this){owner=null;NavigationPrefs.refreshTile(this)}
    }
    private fun removeStrips(){
        val old=strips.values.toList()
        strips.clear()
        applied=null
        if(owner===this){attachedZoneCount=0;zoneBounds=emptyMap()}
        for(view in old)runCatching{wm.removeViewImmediate(view)}
    }
    private fun usable()=owner===this&&connected&&screenAllowed&&NavigationPrefs.enabled(this)&&power.isInteractive&&!keyguard.isKeyguardLocked
    private fun dp(value:Int)=(value*resources.displayMetrics.density+0.5f).toInt().coerceAtLeast(1)
    @Suppress("DEPRECATION")
    private fun geometry():Geometry?{
        val display=displayManager.getDisplay(Display.DEFAULT_DISPLAY) ?: return null
        val point=Point();display.getRealSize(point)
        val density=resources.displayMetrics.density
        if(point.x<=0||point.y<=0||!density.isFinite()||density<=0f)return null
        return Geometry(point.x,point.y,density,display.rotation,NavigationPrefs.width(this),
            NavigationPrefs.threshold(this),config.getBoolean("indicator",true))
    }
    private fun refresh(force:Boolean=false){
        if(!usable()){removeStrips();return}
        val next=geometry() ?: run{removeStrips();return}
        // Keep a live gesture when notifications/config callbacks leave geometry unchanged.
        if(!force&&applied==next&&strips.size==3&&strips.values.all{it.isAttachedToWindow})return
        removeStrips()
        // Avoid status bar, bottom corners and native navigation controls.
        val height=(next.height*0.68f).toInt().coerceIn(1,next.height)
        val edge=dp(next.edgeDp).coerceAtMost((next.width/4).coerceAtLeast(1))
        try{
            addStrip(NavEdge.LEFT,edge,height,Gravity.LEFT or Gravity.CENTER_VERTICAL)
            addStrip(NavEdge.RIGHT,edge,height,Gravity.RIGHT or Gravity.CENTER_VERTICAL)
            addStrip(NavEdge.BOTTOM,dp(180).coerceAtMost((next.width/2).coerceAtLeast(1)),dp(28).coerceAtMost(next.height),Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
            applied=next
            zoneGeneration++
            updateAttachedCount()
        }catch(e:RuntimeException){
            removeStrips()
            android.util.Log.w("DPNavigation","Navigation overlay unavailable",e)
        }
    }
    private fun updateAttachedCount(){
        if(owner!==this)return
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
            if(strips[edge]!==v||!v.isAttachedToWindow||!usable()){
                pointer=-1;gesture.cancel();return@setOnTouchListener true
            }
            if(event.actionMasked==MotionEvent.ACTION_DOWN){touchDownSequence++;lastTouchEdge=edge}
            if(event.actionMasked==MotionEvent.ACTION_CANCEL)touchCancelSequence++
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
                    if(global!=null&&strips[edge]===v&&usable()){
                        val accepted=runCatching{performGlobalAction(global)}.getOrDefault(false)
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
            override fun onViewDetachedFromWindow(v:View){pointer=-1;gesture.cancel();updateAttachedCount()}
        })
        view.addOnLayoutChangeListener{_,_,_,_,_,_,_,_,_->updateAttachedCount()}
        strips[edge]=view
        wm.addView(view,params)
    }
    companion object{
        private var owner:NavigationGestureService?=null
        internal var zoneGeneration=0L;private set
        internal var touchDownSequence=0L;private set
        internal var touchCancelSequence=0L;private set
        internal var lastTouchEdge:NavEdge?=null;private set
        /** Query actual window coordinates, including position-only changes after rotation. Main thread only. */
        internal fun currentGeometryReady():Boolean=owner?.let{it.applied==it.geometry()&&it.applied!=null}==true
        internal fun geometryDiagnostic():String=owner?.let{"applied=${it.applied} current=${it.geometry()} bounds=${currentZoneBounds()}"} ?: "no owner"
        internal fun currentZoneBounds():Map<NavEdge,Rect>{
            owner?.updateAttachedCount()
            return zoneBounds.mapValues{(_,r)->Rect(r)}
        }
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
    companion object{
        internal var listeningNow=false;private set
        internal var publishedState=Tile.STATE_UNAVAILABLE;private set
        internal var clickSequence=0L;private set
        private var owner:NavigationGestureTile?=null
        internal var publishSequence=0L;private set
        internal var missingTileCount=0L;private set
        internal fun refreshListeningTile(){
            // All production callers are on the main thread; dispatch defensively.
            if(Looper.myLooper()!=Looper.getMainLooper()){
                Handler(Looper.getMainLooper()).post{refreshListeningTile()}
                return
            }
            owner?.refresh()
        }
    }
    private var listening=false
    private val tileHandler=Handler(Looper.getMainLooper())
    private var attempts=0
    private val retryTile=Runnable{if(listening&&owner===this)publishTile()}
    private val listener=SharedPreferences.OnSharedPreferenceChangeListener{_,key->
        if((key==null||key=="enabled")&&listening&&owner===this)refresh()
    }
    override fun onStartListening(){
        super.onStartListening()
        owner=this
        if(!listening){listening=true;NavigationPrefs.prefs(this).registerOnSharedPreferenceChangeListener(listener)}
        listeningNow=true
        publishedState=Tile.STATE_UNAVAILABLE
        refresh()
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
        tileHandler.removeCallbacks(retryTile)
        attempts=0
        if(listening){listening=false;NavigationPrefs.prefs(this).unregisterOnSharedPreferenceChangeListener(listener)}
        if(owner===this){owner=null;listeningNow=false;publishedState=Tile.STATE_UNAVAILABLE}
    }
    override fun onClick(){
        super.onClick()
        clickSequence++
        if(NavigationGestureService.connected){
            NavigationPrefs.setEnabled(this,!NavigationPrefs.enabled(this))
        }
        // The service must be explicitly enabled by the user in Android Settings.
        refresh()
    }
    private fun refresh(){
        tileHandler.removeCallbacks(retryTile)
        attempts=0
        publishTile()
    }
    private fun publishTile(){
        if(listening&&owner!==this)return
        val tile=qsTile
        if(tile==null){
            missingTileCount++
            // Older SystemUI can deliver listening before the tile token resolves.
            // Never fabricate a published state or toggle the preference as a retry.
            if(listening&&owner===this&&attempts++<12){
                tileHandler.removeCallbacks(retryTile)
                tileHandler.postDelayed(retryTile,250)
            }
            return
        }
        val desired=if(!NavigationGestureService.connected)Tile.STATE_UNAVAILABLE
            else if(NavigationPrefs.enabled(this))Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.state=desired
        tile.label=getString(R.string.nav_title)
        tile.updateTile()
        if(owner===this){
            publishedState=desired
            publishSequence++
        }
    }
}
