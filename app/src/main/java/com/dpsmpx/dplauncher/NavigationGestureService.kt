// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.view.ViewConfiguration
import android.view.accessibility.AccessibilityManager
import com.dpsmpx.dplauncher.core.EdgeTap
import com.dpsmpx.dplauncher.core.GestureOwnership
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
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.ImageView
import android.os.SystemClock
import java.util.concurrent.Executors
import java.util.concurrent.Future
import com.dpsmpx.dplauncher.core.BottomGesture
import com.dpsmpx.dplauncher.core.BottomPhase
import com.dpsmpx.dplauncher.core.BottomFeedback
import com.dpsmpx.dplauncher.core.BottomZones
import com.dpsmpx.dplauncher.core.NavAction
import com.dpsmpx.dplauncher.core.NavEdge
import com.dpsmpx.dplauncher.core.NavGesture
import com.dpsmpx.dplauncher.core.NavigationProfile
import com.dpsmpx.dplauncher.core.NavigationAvailability
import com.dpsmpx.dplauncher.core.NavigationScreenPolicy
import com.dpsmpx.dplauncher.core.NavigationOverlayRecovery
import com.dpsmpx.dplauncher.core.HomeNavigationPolicy
import com.dpsmpx.dplauncher.core.NavigationTuning
import com.dpsmpx.dplauncher.core.BottomMode
import com.dpsmpx.dplauncher.core.SideMode
import com.dpsmpx.dplauncher.core.TaskAction
import com.dpsmpx.dplauncher.core.SplitAction
import com.dpsmpx.dplauncher.core.WindowResult

/** Separate local preferences: never enable a global input service by importing a backup. */
internal object NavigationPrefs {
    fun prefs(context:Context)=context.getSharedPreferences("navigation_gestures",Context.MODE_PRIVATE)
    fun enabled(context:Context)=prefs(context).getBoolean("enabled",false)
    fun setEnabled(context:Context,value:Boolean){prefs(context).edit().putBoolean("enabled",value).apply()}
    fun refreshTile(context:Context){
        NavigationGestureService.publishHomeReadiness()
        NavigationGestureTile.refreshListeningTile()
        runCatching{TileService.requestListeningState(context,ComponentName(context,NavigationGestureTile::class.java))}
    }
    fun profile(context:Context)=prefs(context).let{NavigationProfile(SideMode.fromStored(it.getString("leftAction",null)),SideMode.fromStored(it.getString("rightAction",null)),BottomMode.fromStored(it.getString("bottomMode",null)))}
    fun width(context:Context)=NavigationTuning.width(prefs(context).getInt("edgeDp",14))
    fun threshold(context:Context)=NavigationTuning.sideDistance(prefs(context).getInt("thresholdDp",44))
    fun size(context:Context,key:String,default:Int,min:Int,max:Int)=prefs(context).getInt(key,default).coerceIn(min,max)
}

/** Receives only touches starting in three small, explicit navigation strips.
 * No window content or keyboard events. User-tap replay while DP gestures are active; window-state
 * events invalidate pending replay without inspecting their content.
 */
class NavigationGestureService:AccessibilityService(){
    private val config by lazy{NavigationPrefs.prefs(this)}
    private val wm by lazy{getSystemService(WindowManager::class.java)}
    private val keyguard by lazy{getSystemService(KeyguardManager::class.java)}
    private val power by lazy{getSystemService(PowerManager::class.java)}
    private val strips=linkedMapOf<NavEdge,View>()
    private var registered=false
    private var replayToken=0L
    private var replaying=false
    private var replayStatus="idle"
    private var replayTimeout:Runnable?=null
    private var windowEpoch=0L
    private var tapEventsReady=false
    private val touchOwnership=GestureOwnership<View>()
    private var displayRegistered=false
    private var screenAllowed=false
    private var lastScreenReady:Boolean?=null
    private fun ownsService()=owner===this&&connected
    private fun interactive()=runCatching{power.isInteractive}.getOrDefault(false)
    private fun unlocked()=runCatching{!keyguard.isKeyguardLocked}.getOrDefault(false)
    private fun displayOn()=runCatching{
        displayManager.getDisplay(Display.DEFAULT_DISPLAY)?.state==Display.STATE_ON
    }.getOrDefault(false)
    private fun shouldObserveScreen()=NavigationScreenPolicy.observe(ownsService(),NavigationPrefs.enabled(this),
        NavigationPrefs.profile(this).edges().isNotEmpty(),screenAllowed,interactive(),accessibility.isTouchExplorationEnabled)
    private val screenObserver=object:Runnable{
        override fun run(){
            if(!shouldObserveScreen())return
            // Keyguard may settle without another display or USER_PRESENT event.
            // No app/IME window contents or input are queried.
            if(screenReady()!=lastScreenReady){
                refresh()
                NavigationPrefs.refreshTile(this@NavigationGestureService)
            }else{
                if(switcher!=null && cards.isNotEmpty() && !recentApps.allowed()){
                    touchOwnership.invalidateAll()
                    stopFeedback()
                }
                scheduleRepair()
                scheduleScreenObservation()
            }
        }
    }
    private fun scheduleScreenObservation(){
        handler.removeCallbacks(screenObserver)
        if(shouldObserveScreen())handler.postDelayed(screenObserver,750)
    }
    private val accessibility by lazy{getSystemService(AccessibilityManager::class.java)}
    private var explorationRegistered=false
    private val displayManager by lazy{getSystemService(DisplayManager::class.java)}
    private val handler=Handler(Looper.getMainLooper())
    private data class Area(val height:Int,val distance:Int)
    private data class Geometry(val width:Int,val height:Int,val density:Float,
        val rotation:Int,val edgeDp:Int,val rightDp:Int,val leftHeight:Int,val rightHeight:Int,
        val thresholdDp:Int,val rightDistance:Int,
        val home:Area,val recents:Area,val carousel:Area,val holdMs:Int,val carouselEnabled:Boolean,val profile:NavigationProfile)
    private var bottomIndicator:View?=null
    private fun updateIndicator(){bottomIndicator?.visibility=if(config.getBoolean("indicator",true))View.VISIBLE else View.INVISIBLE}
    private val windowActions=NavigationWindowActions(this)
    private val recentApps by lazy{NavigationRecents(this)}
    private val recentWorker=Executors.newSingleThreadExecutor()
    private var recentFuture:Future<*>?=null
    @Volatile private var session=0L
    private var cards=emptyList<NavigationRecents.Card>()
    private var feedbackView:LinearLayout?=null
    private var feedbackText:TextView?=null
    private var feedbackIcon:ImageView?=null
    private var feedbackKey=""
    private var carouselView:NavigationCarouselView?=null
    private var switcher:NavigationSwitcherView?=null
    private var cardsReady=false
    private var cardsRequested=false
    private var activeBottomTick:Runnable?=null
    private fun stopFeedback(){
        activeBottomTick?.let{handler.removeCallbacks(it)};activeBottomTick=null
        val old=switcher
        switcher=null
        if(old!=null)runCatching{wm.removeViewImmediate(old)}
        cancelPanelWork();cards=emptyList();cardsReady=false;cardsRequested=false
        hideFeedback()
    }
    private fun hideHint(){
        feedbackView?.let{runCatching{wm.removeViewImmediate(it)}}
        feedbackView=null;feedbackText=null;feedbackIcon=null;feedbackKey=""
    }
    private fun hideCarousel(){
        carouselView?.let{runCatching{wm.removeViewImmediate(it)}}
        carouselView=null
    }
    private fun hideFeedback(){hideHint();hideCarousel()}
    private fun showCarousel(state:BottomFeedback){
        hideHint()
        if(cards.isNotEmpty()&&!recentApps.allowed()){cards=emptyList();cardsReady=true}
        var view=carouselView
        if(view==null){
            val next=NavigationCarouselView(this)
            val h=applied?.height ?: resources.displayMetrics.heightPixels
            val height=minOf(dp(390),(h*0.68f).toInt()).coerceAtLeast(dp(120))
            val params=WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT,height,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM,PixelFormat.TRANSLUCENT).apply{
                gravity=Gravity.CENTER;title="DP Recent apps carousel"
                if(Build.VERSION.SDK_INT>=30)setFitInsetsTypes(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            }
            if(runCatching{wm.addView(next,params)}.isFailure)return
            carouselView=next;view=next
        }
        view?.update(cards,state,!cardsReady)
    }
    private fun showFeedback(label:String,card:NavigationRecents.Card?=null){
        hideCarousel()
        val key=label+"|"+card?.packageName
        if(feedbackKey==key&&feedbackView?.isAttachedToWindow==true)return
        if(feedbackView==null){
            val panel=LinearLayout(this).apply{
                orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL
                setPadding(dp(14),dp(10),dp(14),dp(10))
                importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                background=GradientDrawable().apply{setColor(Color.argb(235,28,34,43));cornerRadius=dp(14).toFloat();setStroke(dp(1),Color.argb(190,150,160,174))}
            }
            val icon=ImageView(this).apply{visibility=View.GONE}
            val labelView=TextView(this).apply{setTextColor(Color.WHITE);textSize=13f;maxWidth=dp(230);maxLines=3}
            panel.addView(icon,LinearLayout.LayoutParams(dp(36),dp(36)).apply{rightMargin=dp(10)})
            panel.addView(labelView,LinearLayout.LayoutParams(-2,-2))
            val params=WindowManager.LayoutParams(-2,-2,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM,PixelFormat.TRANSLUCENT).apply{
                gravity=Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL;y=dp(100);title="DP Gesture feedback"
                if(Build.VERSION.SDK_INT>=30)setFitInsetsTypes(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            }
            if(runCatching{wm.addView(panel,params)}.isFailure)return
            feedbackView=panel;feedbackText=labelView;feedbackIcon=icon
        }
        feedbackKey=key
        feedbackText?.text=label
        feedbackIcon?.apply{visibility=if(card==null)View.GONE else View.VISIBLE;setImageDrawable(card?.icon)}
    }
    private fun loadRecents(onLoaded:()->Unit){
        if(cardsRequested)return
        cardsRequested=true
        val token=++session
        recentFuture?.cancel(true);cards=emptyList();cardsReady=false
        recentFuture=recentWorker.submit{
            val result=runCatching{recentApps.load()}.getOrDefault(emptyList())
            handler.post{if(token==session&&usable()){
                cards=if(recentApps.allowed())result else emptyList();cardsReady=true;onLoaded()
            }}
        }
    }
    private fun rootAllowed(token:Long)=token==session&&config.getBoolean(NavigationSu.ENABLED,false)&&
        NavigationPrefs.enabled(this)&&NavigationPrefs.profile(this).bottom==BottomMode.SWITCHER&&
        interactive()&&unlocked()&&!accessibility.isTouchExplorationEnabled

    private fun loadTasks(panel:NavigationSwitcherView){
        panel.loadingTasks()
        val token=session
        recentFuture=recentWorker.submit{
            val tasks=NavigationRootTasks(this,{rootAllowed(token)})
            val groups=runCatching{tasks.load()}.getOrNull()
            handler.post{
                if(switcher===panel && token==session && usable()){
                    if(groups==null){
                        // No repeated su prompts after a denial or unknown OEM format.
                        config.edit().remove(NavigationSu.ENABLED).apply()
                        android.widget.Toast.makeText(this,AppLanguage.text(this,R.string.nav_root_failed),android.widget.Toast.LENGTH_LONG).show()
                    }else panel.showTasks(groups)
                }
            }
        }
    }

    private fun performTask(target:SwitchTarget.Task){
        val token=session
        if(!usable()||!rootAllowed(token))return
        recentFuture=recentWorker.submit{
            val tasks=NavigationRootTasks(this,{rootAllowed(token)})
            val confirmed=runCatching{tasks.perform(target.task,target.action)}.getOrDefault(false)
            handler.post{
                if(token==session&&usable()){
                    val message=when{
                        !confirmed->R.string.nav_tasks_unconfirmed
                        target.action==TaskAction.REMOVE->R.string.nav_tasks_removed
                        target.action==TaskAction.STOP->R.string.nav_tasks_stopped
                        else->return@post
                    }
                    android.widget.Toast.makeText(this,AppLanguage.text(this,message),android.widget.Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun readWindows(panel: NavigationSwitcherView) {
        val systemToggle = windowActions.canToggleSplit()
        if (Build.VERSION.SDK_INT !in 35..36 || !rootAllowed(session)) {
            panel.showWindows(systemToggle)
            return
        }
        cancelPanelWork()
        val token = session
        panel.loadingWindows()
        recentFuture = recentWorker.submit {
            val options = runCatching { NavigationRootTasks(this,{rootAllowed(token)}).splitOptions() }.getOrNull()
            handler.post {
                if (session == token && switcher === panel && panel.pinned && usable())
                    panel.showWindows(systemToggle,options)
            }
        }
    }

    private fun shortcutReady() = Build.VERSION.SDK_INT in 35..36 && switcher == null &&
        recentFuture?.isDone != false && usable() && rootAllowed(session) &&
        NavigationWindowActions.freeformSupported(this)

    private fun adjustShortcut(name: android.content.ComponentName, uid: Int) {
        val token = session
        val deadline = SystemClock.elapsedRealtime() + 3500L
        recentFuture = recentWorker.submit {
            val result = runCatching {
                NavigationRootTasks(this,{rootAllowed(token)}).afterShortcut(name,uid,deadline)
            }.getOrDefault(WindowResult.UNCONFIRMED)
            handler.post {
                if (session == token && usable() && result != WindowResult.VERIFIED)
                    android.widget.Toast.makeText(this,AppLanguage.text(this,R.string.nav_float_unverified),
                        android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun changeWindow(target: SwitchTarget) {
        val token = session
        if (!usable() || !rootAllowed(token)) return
        recentFuture = recentWorker.submit {
            val result = runCatching {
                val backend = NavigationRootTasks(this,{rootAllowed(token)})
                when (target) {
                    is SwitchTarget.Split -> backend.performSplit(target.request)
                    is SwitchTarget.Reframe -> backend.performWindow(target.request)
                    else -> return@submit
                }
            }
                .getOrDefault(WindowResult.UNCONFIRMED)
            handler.post {
                if (session != token || !usable()) return@post
                val message = when {
                    result == WindowResult.UNAVAILABLE && target is SwitchTarget.Reframe -> R.string.nav_float_stale
                    result == WindowResult.UNAVAILABLE -> R.string.nav_split_stale
                    result == WindowResult.UNCONFIRMED -> R.string.nav_split_unknown
                    target is SwitchTarget.Split && target.request.action == SplitAction.ENTER -> R.string.nav_split_started
                    else -> return@post
                }
                android.widget.Toast.makeText(this,AppLanguage.text(this,message),android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }

    private var lastManagerRead = -2000L
    @Volatile private var cancelBatch = false

    private fun cancelPanelWork() {
        session++
        recentFuture?.cancel(true)
        recentFuture = null
    }

    private fun readManager(panel: NavigationSwitcherView) {
        cancelPanelWork()
        val token = session
        val root = config.getBoolean(NavigationSu.ENABLED,false)
        panel.loadingManager()
        // Only a visible, explicitly opened page can schedule one read.
        val wait = (lastManagerRead + 2000L - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
        handler.postDelayed({
            if (session != token || switcher !== panel || !panel.pinned || !usable()) return@postDelayed
            lastManagerRead = SystemClock.elapsedRealtime()
            recentFuture = recentWorker.submit {
                val snapshot = runCatching {
                    if (root) NavigationRootTasks(this,{rootAllowed(token)}).manager()
                    else ManagerSnapshot.memory(this)
                }.getOrNull()
                handler.post {
                    if (token == session && switcher === panel && usable()) {
                        val delay = (lastManagerRead + 2000L - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
                        panel.showManager(snapshot,delay)
                    }
                }
            }
        },wait)
    }

    private fun closeAll(panel: NavigationSwitcherView, request: SwitchTarget.CloseAll) {
        if (!rootAllowed(session) || !usable() || request.tasks.isEmpty()) return
        cancelPanelWork()
        val token = session
        cancelBatch = false
        panel.startBatch(request.tasks.size)
        recentFuture = recentWorker.submit {
            val backend = NavigationRootTasks(this,{ !cancelBatch && rootAllowed(token) })
            val result = backend.closeAll(request.tasks) { done,total ->
                handler.post {
                    if (session == token && switcher === panel) panel.batchProgress(done,total)
                }
            }
            handler.post {
                if (session == token && switcher === panel && usable()) panel.batchFinished(result)
            }
        }
    }

    private fun showSwitcher(x:Float,y:Float,choose:(SwitchTarget)->Unit):Boolean{
        hideFeedback()
        lateinit var panel:NavigationSwitcherView
        panel=NavigationSwitcherView(this){target->
            if(switcher===panel && panel.pinned){
                when(target){
                    SwitchTarget.Windows->readWindows(panel)
                    is SwitchTarget.Split,is SwitchTarget.Reframe->{
                        if(!usable()||!panel.hasWindowFocus())return@NavigationSwitcherView
                        stopFeedback()
                        changeWindow(target)
                    }
                    is SwitchTarget.LaunchWindow->{
                        if(!usable()||!panel.hasWindowFocus())return@NavigationSwitcherView
                        stopFeedback()
                        if(usable()&&!recentApps.open(target.card,true))
                            android.widget.Toast.makeText(this,AppLanguage.text(this,R.string.nav_switcher_refused),android.widget.Toast.LENGTH_SHORT).show()
                    }
                    SwitchTarget.ToggleSplit->{
                        if(!usable()||!panel.hasWindowFocus())return@NavigationSwitcherView
                        stopFeedback()
                        if(usable()&&!windowActions.toggleSplit())
                            android.widget.Toast.makeText(this,AppLanguage.text(this,R.string.nav_split_refused),android.widget.Toast.LENGTH_LONG).show()
                    }
                    SwitchTarget.Manager->readManager(panel)
                    SwitchTarget.LeaveManager->cancelPanelWork()
                    is SwitchTarget.CloseAll->closeAll(panel,target)
                    SwitchTarget.CancelBatch->cancelBatch=true
                    else->{stopFeedback();choose(target)}
                }
            }
        }
        panel.begin(x,y)
        val params=WindowManager.LayoutParams(-1,-1,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM,PixelFormat.TRANSLUCENT).apply{
            title="DP app switcher"
            if(Build.VERSION.SDK_INT>=30)setFitInsetsTypes(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
        }
        if(runCatching{wm.addView(panel,params)}.isFailure)return false
        switcher=panel
        if(config.getBoolean(NavigationSu.ENABLED,false)){
            loadTasks(panel)
        }else if(recentApps.allowed()){
            loadRecents{if(switcher===panel)panel.showHistory(cards,recentApps.allowed())}
        }else panel.showHistory(emptyList(),false)
        return true
    }
    private fun pinSwitcher(panel:NavigationSwitcherView){
        activeBottomTick?.let{handler.removeCallbacks(it)};activeBottomTick=null
        val params=panel.layoutParams as WindowManager.LayoutParams
        params.flags=WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM
        panel.pin()
        if(runCatching{wm.updateViewLayout(panel,params)}.isFailure)stopFeedback()
    }
    private fun cardFor(offset:Int)=cards.getOrNull(offset)
    private fun showBottom(state:BottomFeedback,visual:Boolean){
        when(state.phase){
            BottomPhase.IDLE->hideFeedback()
            BottomPhase.HOME->if(visual)showFeedback(AppLanguage.text(this,R.string.nav_feedback_home)) else hideFeedback()
            BottomPhase.RECENTS->if(visual)showFeedback(AppLanguage.text(this,R.string.nav_feedback_recents)) else hideFeedback()
            BottomPhase.CAROUSEL,BottomPhase.OPEN,BottomPhase.CANCEL->showCarousel(state)
        }
    }
    private var applied:Geometry?=null
    private var attachDeadline=0L
    private val recovery=NavigationOverlayRecovery()
    private var repairScheduled=false
    private val repair=Runnable{
        repairScheduled=false
        if(ownsService()&&usable()&&!active)refresh(reason="overlay recovery")
    }
    private fun cancelRepair(){
        handler.removeCallbacks(repair)
        repairScheduled=false
    }
    private fun scheduleRepair(){
        if(!ownsService()||!usable()||active||repairScheduled||attachDeadline>SystemClock.uptimeMillis())return
        val delay=recovery.nextDelay() ?: return
        repairScheduled=true
        handler.postDelayed(repair,delay)
    }
    private val attachRetry=Runnable{
        if(ownsService()){
            attachDeadline=0L
            scheduleRepair()
        }
    }
    private fun externalRecovery(reason:String){
        if(!ownsService()||!usable()||active)return
        if(!repairScheduled&&attachDeadline<=SystemClock.uptimeMillis()){
            recovery.reset()
            refresh(reason=reason)
        }
    }
    private val displayListener=object:DisplayManager.DisplayListener{
        override fun onDisplayAdded(displayId:Int){if(displayId==Display.DEFAULT_DISPLAY&&ownsService())refreshAfterGeometryChange()}
        override fun onDisplayRemoved(displayId:Int){
            if(displayId==Display.DEFAULT_DISPLAY&&ownsService()){
                lastScreenReady=false;updateTapEvents();removeStrips();scheduleScreenObservation();NavigationPrefs.refreshTile(this@NavigationGestureService)
            }
        }
        override fun onDisplayChanged(displayId:Int){if(displayId==Display.DEFAULT_DISPLAY&&ownsService())refreshAfterGeometryChange()}
    }
    private val retry=Runnable{if(ownsService()){refresh(reason="settled display/screen");NavigationPrefs.refreshTile(this)}}
    private val explorationListener=AccessibilityManager.TouchExplorationStateChangeListener{
        // Never intercept TalkBack exploration or replay touches while it is active.
        if(owner===this&&connected){updateTapEvents();refresh();NavigationPrefs.refreshTile(this)}
    }
    private val listener=SharedPreferences.OnSharedPreferenceChangeListener{_,key->
        if(!ownsService())return@OnSharedPreferenceChangeListener
        if(key==NavigationSu.ENABLED){
            touchOwnership.invalidateAll()
            stopFeedback()
        }
        // Haptic and unrelated preferences must not cancel an ongoing swipe.
        if(key==null||key in setOf("enabled","leftAction","rightAction","bottomMode","edgeDp","rightEdgeDp","leftHeight","rightHeight","thresholdDp","rightDistance","homeHeight","homeDistance","recentsHeight","recentsDistance","carouselHeight","carouselDistance","holdMs","carouselEnabled")){
            recovery.reset();refresh()
        }
        if(key==null||key=="indicator")updateIndicator()
        if(key=="feedback"&&!config.getBoolean("feedback",true))hideHint()
        if(key==null||key in setOf("enabled","leftAction","rightAction","bottomMode"))NavigationPrefs.refreshTile(this)
    }
    private val screen=object:BroadcastReceiver(){
        override fun onReceive(context:Context?,intent:Intent?){
            if(!ownsService())return
            if(intent?.action==Intent.ACTION_WALLPAPER_CHANGED){
                externalRecovery("wallpaper changed")
                return
            }
            handler.removeCallbacks(retry)
            when(intent?.action){
                Intent.ACTION_SCREEN_OFF->{
                    screenAllowed=false;lastScreenReady=false
                    handler.removeCallbacks(screenObserver);updateTapEvents();removeStrips()
                }
                Intent.ACTION_SCREEN_ON,Intent.ACTION_USER_PRESENT->{
                    screenAllowed=true;recovery.reset();refresh()
                    // Screen and keyguard state may settle just after the broadcast.
                    handler.postDelayed(retry,250)
                }
            }
            NavigationPrefs.refreshTile(this@NavigationGestureService)
        }
    }
    override fun onServiceConnected(){
        super.onServiceConnected()
        owner?.takeIf{it!==this}?.cleanup()
        owner=this
        lastAction=null;lastActionAccepted=false
        connected=true
        lastScreenReady=null
        screenAllowed=interactive()
        recovery.reset()
        if(!registered){
            config.registerOnSharedPreferenceChangeListener(listener)
            val filter=IntentFilter().apply{
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
                addAction(Intent.ACTION_WALLPAPER_CHANGED)
            }
            if(Build.VERSION.SDK_INT>=33)registerReceiver(screen,filter,Context.RECEIVER_NOT_EXPORTED)
            else registerReceiver(screen,filter)
            registered=true
        }
        if(!displayRegistered){
            displayManager.registerDisplayListener(displayListener,handler)
            displayRegistered=true
        }
        if(!explorationRegistered)explorationRegistered=accessibility.addTouchExplorationStateChangeListener(explorationListener)
        updateTapEvents()
        refresh()
        NavigationPrefs.refreshTile(this)
    }
    private fun updateTapEvents(){
        val wanted=NavigationScreenPolicy.observeTapWindows(usable(),canDispatchTap())
        val previous=tapEventsReady
        tapEventsReady=runCatching{
            val info=serviceInfo ?: return@runCatching false
            val mask=if(wanted)AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED else 0
            if(info.eventTypes!=mask){
                info.eventTypes=mask
                setServiceInfo(info)
            }
            wanted
        }.getOrDefault(false)
        // Enabling/disabling forwarding must not authorize a touch begun in another mode.
        if(previous!=tapEventsReady)windowEpoch++
    }
    override fun onAccessibilityEvent(event:AccessibilityEvent?){
        if(ownsService()&&event?.eventType==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED){
            windowEpoch++
            scheduleRepair()
        }
    }
    override fun onInterrupt(){
        if(!ownsService())return
        // Android interrupts feedback; do not remove healthy input windows.
        // Cancel the current stream/replay, but retain ownership until its UP/CANCEL.
        interruptSequence++
        windowEpoch++
        touchOwnership.invalidateAll()
        stopFeedback()
        if(replaying)finishReplay(replayToken)
        refresh(reason="feedback interrupt")
    }
    private fun refreshAfterGeometryChange(){
        if(!ownsService())return
        recovery.reset()
        refresh(reason="display/configuration")
        handler.removeCallbacks(retry)
        handler.postDelayed(retry,300)
    }
    override fun onConfigurationChanged(newConfig:Configuration){
        super.onConfigurationChanged(newConfig)
        if(switcher!=null){
            touchOwnership.invalidateAll()
            stopFeedback()
        }
        refreshAfterGeometryChange()
    }
    override fun onUnbind(intent:Intent?):Boolean{cleanup();return super.onUnbind(intent)}
    override fun onDestroy(){cleanup();recentWorker.shutdownNow();super.onDestroy()}
    private fun cleanup(){
        screenAllowed=false;lastScreenReady=null
        handler.removeCallbacks(retry)
        handler.removeCallbacks(screenObserver)
        if(explorationRegistered){accessibility.removeTouchExplorationStateChangeListener(explorationListener);explorationRegistered=false}
        if(displayRegistered){displayManager.unregisterDisplayListener(displayListener);displayRegistered=false}
        if(registered){
            config.unregisterOnSharedPreferenceChangeListener(listener)
            unregisterReceiver(screen);registered=false
        }
        if(owner===this)connected=false
        updateTapEvents()
        removeStrips()
        if(owner===this){owner=null;NavigationPrefs.refreshTile(this)}
    }
    private fun removeStrips(){
        handler.removeCallbacks(attachRetry);attachDeadline=0L
        cancelRepair()
        replayToken++;replaying=false;replayTimeout?.let{handler.removeCallbacks(it)};replayTimeout=null;touchOwnership.reset()
        stopFeedback()
        val old=strips.values.toList()
        strips.clear()
        bottomIndicator=null
        applied=null
        if(owner===this){attachedZoneCount=0;zoneBounds=emptyMap();publishHomeReadiness()}
        for(view in old)runCatching{wm.removeViewImmediate(view)}
    }
    private fun screenReady()=NavigationScreenPolicy.ready(screenAllowed,interactive(),unlocked(),displayOn())
    private fun screenBounds(view:View):Rect?{
        if(!view.isAttachedToWindow||view.width<=0||view.height<=0)return null
        val xy=IntArray(2);view.getLocationOnScreen(xy)
        return Rect(xy[0],xy[1],xy[0]+view.width,xy[1]+view.height)
    }
    private fun usable()=ownsService()&&NavigationPrefs.enabled(this)&&
        NavigationPrefs.profile(this).edges().isNotEmpty()&&!accessibility.isTouchExplorationEnabled&&screenReady()
    private fun readiness()=NavigationAvailability.resolve(owner===this&&connected,NavigationPrefs.enabled(this),
        NavigationPrefs.profile(this).edges().isNotEmpty(),accessibility.isTouchExplorationEnabled,screenReady(),active)
    private fun canDispatchTap()=runCatching{
        (serviceInfo?.capabilities?.and(android.accessibilityservice.AccessibilityServiceInfo.CAPABILITY_CAN_PERFORM_GESTURES) ?: 0)!=0
    }.getOrDefault(false)
    private fun tapEnabled()=tapEventsReady&&usable()&&canDispatchTap()
    private fun replayBounds():Map<NavEdge,Rect>?{
        if(strips.isEmpty())return null
        val result=linkedMapOf<NavEdge,Rect>()
        for((edge,view) in strips)result[edge]=screenBounds(view) ?: return null
        return result
    }
    private fun finishReplay(token:Long){
        if(token!=replayToken||!replaying)return
        replaying=false;replayTimeout?.let{handler.removeCallbacks(it)};replayTimeout=null
        if(!usable()||applied!=geometry()){refresh(force=true,reason="replay geometry");return}
        var ok=true
        for(view in strips.values){
            val params=view.layoutParams as? WindowManager.LayoutParams
            if(params==null||!view.isAttachedToWindow){ok=false;continue}
            params.flags=params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            if(runCatching{wm.updateViewLayout(view,params)}.isFailure)ok=false
        }
        if(!ok)refresh(force=true,reason="replay flag restore")
    }
    private fun relayTap(source:View,px:Float,py:Float,epoch:Long?){
        if(replaying||!usable()||!tapEnabled()||touchOwnership.busy||source !in strips.values||epoch==null||epoch!=windowEpoch){replayStatus="initial guard";return}
        val g=applied ?: return
        if(geometry()!=g)return
        val initialBounds=replayBounds() ?: return
        val sourceBounds=screenBounds(source) ?: return
        if(!px.isFinite()||!py.isFinite()||px<0||py<0||px>=g.width||py>=g.height||
            !sourceBounds.contains(px.toInt(),py.toInt()))return
        val token=++replayToken
        replaying=true;replayStatus="preparing"
        // Every strip is made non-touchable, including overlapping corners.
        for(view in strips.values){
            val params=view.layoutParams as? WindowManager.LayoutParams
            if(params==null||!view.isAttachedToWindow){finishReplay(token);return}
            params.flags=params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            if(runCatching{wm.updateViewLayout(view,params)}.isFailure){finishReplay(token);return}
        }
        val timeout=Runnable{replayStatus="timeout";finishReplay(token)}
        replayTimeout=timeout;handler.postDelayed(timeout,500)
        val start=SystemClock.uptimeMillis()
        // Relayout is asynchronous in WindowManager. Wait beyond two frames for
        // input-window publication, including on newer Android versions.
        source.postOnAnimation{handler.postDelayed(replay@{
            if(token!=replayToken||!replaying)return@replay
            if(!usable()||!tapEnabled()||epoch!=windowEpoch||applied!=g||geometry()!=g||
                replayBounds()!=initialBounds||source !in strips.values||
                strips.values.any{view->
                    val params=view.layoutParams as? WindowManager.LayoutParams
                    params==null||params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE==0
                }||SystemClock.uptimeMillis()-start>250||touchOwnership.busy){
                replayStatus=if(epoch!=windowEpoch)"window changed" else "dispatch guard"
                finishReplay(token);return@replay
            }
            replayStatus="dispatching"
            val path=Path().apply{moveTo(px,py)}
            val gesture=GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path,0,32)).build()
            val accepted=runCatching{dispatchGesture(gesture,object:GestureResultCallback(){
                override fun onCompleted(gestureDescription:GestureDescription){if(token==replayToken)replayStatus="completed";finishReplay(token)}
                override fun onCancelled(gestureDescription:GestureDescription){if(token==replayToken)replayStatus="cancelled";finishReplay(token)}
            },handler)}.getOrDefault(false)
            if(!accepted){replayStatus="dispatch rejected";finishReplay(token)}
        },64)}
    }
    private fun dp(value:Int)=(value*resources.displayMetrics.density+0.5f).toInt().coerceAtLeast(1)
    @Suppress("DEPRECATION")
    private fun geometry():Geometry?{
        val display=displayManager.getDisplay(Display.DEFAULT_DISPLAY) ?: return null
        val point=Point();display.getRealSize(point)
        val density=resources.displayMetrics.density
        if(point.x<=0||point.y<=0||!density.isFinite()||density<=0f)return null
        fun size(key:String,default:Int,min:Int,max:Int)=NavigationPrefs.size(this,key,default,min,max)
        val threshold=NavigationPrefs.threshold(this)
        fun area(prefix:String)=Area(NavigationTuning.bottomHeight(config.getInt(prefix+"Height",40)),NavigationTuning.bottomDistance(config.getInt(prefix+"Distance",threshold)))
        return Geometry(point.x,point.y,density,display.rotation,NavigationPrefs.width(this),
            NavigationTuning.width(config.getInt("rightEdgeDp",NavigationPrefs.width(this))),NavigationTuning.sideHeight(config.getInt("leftHeight",68)),NavigationTuning.sideHeight(config.getInt("rightHeight",68)),
            threshold,NavigationTuning.sideDistance(config.getInt("rightDistance",threshold)),
            area("home"),area("recents"),area("carousel"),NavigationTuning.hold(config.getInt("holdMs",300)),config.getBoolean("carouselEnabled",false),NavigationPrefs.profile(this))
    }
    private fun refresh(force:Boolean=false,reason:String="state change"){
        if(!ownsService())return
        lastScreenReady=screenReady()
        updateTapEvents()
        scheduleScreenObservation()
        if(!usable()){recovery.reset();removeStrips();return}
        val next=geometry() ?: run{removeStrips();scheduleRepair();return}
        val same=applied==next&&strips.keys==next.profile.edges()
        val laidOut=same&&strips.values.all{screenBounds(it)!=null}
        val now=SystemClock.uptimeMillis()
        // addView is asynchronous. A duplicate display/screen callback must not
        // remove an identical generation before WindowManager has attached it.
        if(NavigationScreenPolicy.keepWindows(force,same,laidOut,now,attachDeadline)){
            if(laidOut){handler.removeCallbacks(attachRetry);attachDeadline=0L;cancelRepair();recovery.reset()}
            return
        }
        android.util.Log.i("DPNavigation","Rebuild zones reason=$reason force=$force same=$same ready=$laidOut generation=$zoneGeneration")
        removeStrips()
        // Keep side zones away from status/navigation bars; bottom spans available width.
        fun sideHeight(percent:Int)=(next.height*percent/100).coerceIn(1,next.height)
        fun sideWidth(value:Int)=dp(value).coerceAtMost((next.width/4).coerceAtLeast(1))
        val areas=when(next.profile.bottom){
            BottomMode.DP->listOf(next.home,next.recents)+(if(next.carouselEnabled)listOf(next.carousel) else emptyList())
            BottomMode.SWITCHER->listOf(next.home,next.recents)
            BottomMode.HOME->listOf(next.home)
            BottomMode.RECENTS->listOf(next.recents)
            BottomMode.OFF->emptyList()
        }
        // Legacy per-action width preferences intentionally no longer restrict the bottom edge.
        val bottomWidth=WindowManager.LayoutParams.MATCH_PARENT
        val bottomHeight=dp(areas.maxOfOrNull{it.height} ?: 20).coerceAtMost(next.height)
        try{
            if(NavEdge.LEFT in next.profile.edges())addStrip(NavEdge.LEFT,sideWidth(next.edgeDp),sideHeight(next.leftHeight),Gravity.LEFT or Gravity.CENTER_VERTICAL,next)
            if(NavEdge.RIGHT in next.profile.edges())addStrip(NavEdge.RIGHT,sideWidth(next.rightDp),sideHeight(next.rightHeight),Gravity.RIGHT or Gravity.CENTER_VERTICAL,next)
            if(NavEdge.BOTTOM in next.profile.edges())addStrip(NavEdge.BOTTOM,bottomWidth,bottomHeight,Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL,next)
            applied=next
            zoneGeneration++
            attachDeadline=SystemClock.uptimeMillis()+500L
            handler.postAtTime(attachRetry,attachDeadline)
            updateAttachedCount()
            NavigationPrefs.refreshTile(this)
        }catch(e:RuntimeException){
            removeStrips()
            android.util.Log.w("DPNavigation","Navigation overlay unavailable",e)
            scheduleRepair()
        }
    }
    private fun updateAttachedCount(){
        if(owner!==this)return
        val previousCount=attachedZoneCount
        attachedZoneCount=strips.values.count{it.isAttachedToWindow}
        // Screen coordinates describe only our own overlay windows, never other applications.
        zoneBounds=strips.mapNotNull{(edge,view)->screenBounds(view)?.let{edge to it}}.toMap()
        if(previousCount!=attachedZoneCount)NavigationPrefs.refreshTile(this)
        if(applied!=null&&zoneBounds.keys==applied?.profile?.edges()&&attachedZoneCount==zoneBounds.size){
            handler.removeCallbacks(attachRetry);attachDeadline=0L
            cancelRepair();recovery.reset()
        }
        publishHomeReadiness()
    }
    private fun addStrip(edge:NavEdge,width:Int,height:Int,gravity:Int,geometry:Geometry){
        val view=FrameLayout(this).apply{
            importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            if(edge==NavEdge.BOTTOM){
                val handle=View(this@NavigationGestureService).apply{
                    background=GradientDrawable().apply{
                        setColor(Color.argb(190,230,230,230));cornerRadius=dp(3).toFloat()
                        setStroke(dp(1),Color.argb(180,45,45,45))
                    }
                }
                bottomIndicator=handle
                addView(handle,FrameLayout.LayoutParams(dp(88),dp(4),Gravity.CENTER))
                updateIndicator()
            }
        }
        val threshold=if(edge==NavEdge.RIGHT)geometry.rightDistance else geometry.thresholdDp
        val gesture=NavGesture(edge,threshold.toFloat())
        val bottom=BottomGesture((if(geometry.profile.bottom==BottomMode.RECENTS)geometry.recents.distance else geometry.home.distance).toFloat(),geometry.recents.distance.toFloat(),geometry.carousel.distance.toFloat(),geometry.holdMs.toLong())
        var pointer=-1
        val tap=EdgeTap(ViewConfiguration.get(this).scaledTouchSlop.toFloat().coerceAtLeast(1f))
        var tapEpoch:Long?=null
        var touchBounds:Rect?=null
        fun sameTouchBounds()=touchBounds!=null&&screenBounds(view)==touchBounds
        val density=geometry.density
        // Android may batch several motion samples into one dispatch. Preserve
        // their spatial order without backdating the bottom recognizer past a
        // previously delivered hold tick. Only the final state is rendered.
        fun consumeHistory(event:MotionEvent,now:Long){
            val originX=event.rawX-event.x
            val originY=event.rawY-event.y
            for(i in 0 until event.historySize){
                val hx=event.getHistoricalX(i)+originX
                val hy=event.getHistoricalY(i)+originY
                val time=event.getHistoricalEventTime(i)
                tap.move(hx,hy,time)
                if(edge==NavEdge.BOTTOM)bottom.move(hx/density,hy/density,now,time)
                else gesture.move(hx/density,hy/density,time)
            }
        }
        fun clearLocal(){pointer=-1;touchBounds=null;tapEpoch=null;tap.cancel();gesture.cancel();bottom.cancel()}
        fun finishStream(){
            if(touchOwnership.owns(view))stopFeedback()
            clearLocal();touchOwnership.end(view)
        }
        fun invalidateStream(){
            if(touchOwnership.owns(view))stopFeedback()
            touchOwnership.invalidate(view);clearLocal()
        }
        fun dispatch(action:NavAction?,card:NavigationRecents.Card?=null){
            if(strips[edge]!==view||!usable())return
            if(action!=null||card!=null){
                val accepted=if(action!=null)windowActions.request(action)
                    else card?.let{recentApps.open(it)}==true
                if(action!=null){lastAction=action;lastActionAccepted=accepted;actionSequence++}
                if(!accepted && (action==NavAction.HOME||geometry.profile.bottom==BottomMode.SWITCHER))
                    android.widget.Toast.makeText(this,AppLanguage.text(this,R.string.nav_switcher_refused),android.widget.Toast.LENGTH_SHORT).show()
                if(accepted&&config.getBoolean("haptic",true))view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            }
        }
        fun selectTarget(target:SwitchTarget){
            when(target){
                SwitchTarget.Home->dispatch(NavAction.HOME)
                SwitchTarget.Overview->dispatch(NavAction.RECENTS)
                is SwitchTarget.App->dispatch(null,target.card)
                is SwitchTarget.Task->performTask(target)
                SwitchTarget.Windows,SwitchTarget.ToggleSplit,is SwitchTarget.Split,
                is SwitchTarget.Reframe,is SwitchTarget.LaunchWindow,
                SwitchTarget.Manager,SwitchTarget.LeaveManager,SwitchTarget.CancelBatch,
                is SwitchTarget.CloseAll,SwitchTarget.Cancel,SwitchTarget.Stay->Unit
            }
        }
        var rawX=0f
        var rawY=0f
        fun feedback(state:BottomFeedback,tick:Boolean=false){
            if(geometry.profile.bottom==BottomMode.SWITCHER){
                // Latch the panel until UP/CANCEL. Moving along the list must
                // not turn a held gesture back into HOME.
                val existing=switcher
                if(existing!=null){
                    existing.point(rawX,rawY,tick)
                    return
                }
                if(state.phase==BottomPhase.RECENTS && showSwitcher(rawX,rawY,::selectTarget))return
            }
            if((state.phase==BottomPhase.CAROUSEL||state.phase==BottomPhase.OPEN)&&!cardsRequested){
                loadRecents{if(pointer>=0&&touchOwnership.owns(view)){
                    bottom.setCardCount(cards.size);showBottom(geometry.profile.feedback(bottom.current()),config.getBoolean("feedback",true))
                }}
            }
            showBottom(geometry.profile.feedback(state),config.getBoolean("feedback",true))
        }
        view.setOnTouchListener{v,event->
            if(strips[edge]!==v||!v.isAttachedToWindow||!usable()){
                finishStream();return@setOnTouchListener true
            }
            if(replaying){finishStream();finishReplay(replayToken);return@setOnTouchListener true}
            // IME/rotation/insets can reposition a strip without changing display dimensions.
            // Never interpret coordinates from two different window positions as one gesture.
            if(pointer>=0&&event.actionMasked!=MotionEvent.ACTION_DOWN&&!sameTouchBounds()){
                invalidateStream()
                if(event.actionMasked==MotionEvent.ACTION_UP||event.actionMasked==MotionEvent.ACTION_CANCEL)finishStream()
                return@setOnTouchListener true
            }
            rawX=event.rawX;rawY=event.rawY
            val x=rawX/density;val y=rawY/density
            val now=SystemClock.uptimeMillis()
            if(event.actionMasked==MotionEvent.ACTION_DOWN){touchDownSequence++;lastTouchEdge=edge}
            if(event.actionMasked==MotionEvent.ACTION_CANCEL)touchCancelSequence++
            when(event.actionMasked){
                MotionEvent.ACTION_DOWN->{
                    clearLocal()
                    if(!touchOwnership.begin(v)){stopFeedback();return@setOnTouchListener true}
                    stopFeedback();pointer=event.getPointerId(0)
                    touchBounds=screenBounds(v)
                    if(touchBounds==null){invalidateStream();return@setOnTouchListener true}
                    tapEpoch=if(tapEnabled())windowEpoch else null
                    tap.down(event.rawX,event.rawY,event.eventTime)
                    if(edge==NavEdge.BOTTOM){
                        fun inArea(a:Area)=event.y>=v.height-dp(a.height)
                        val canCarousel=geometry.profile.bottom==BottomMode.DP&&geometry.carouselEnabled&&recentApps.allowed()&&inArea(geometry.carousel)
                        val zones=geometry.profile.bottomZones(inArea(geometry.home),inArea(geometry.recents),canCarousel)
                        bottom.down(x,y,now,zones,geometry.profile.bottom!=BottomMode.RECENTS&&
                            config.getBoolean("quickHome",false),event.eventTime)
                        val tick=object:Runnable{
                            override fun run(){
                                if(pointer<0||strips[edge]!==v||!usable()||!touchOwnership.owns(v)||!sameTouchBounds()){
                                    invalidateStream();return
                                }
                                feedback(bottom.tick(SystemClock.uptimeMillis()),tick=true)
                                handler.postDelayed(this,60)
                            }
                        }
                        activeBottomTick=tick;handler.postDelayed(tick,60)
                    }else gesture.down(x,y)
                }
                MotionEvent.ACTION_MOVE->if(pointer>=0&&touchOwnership.owns(v)&&event.pointerCount==1&&event.getPointerId(0)==pointer){
                    consumeHistory(event,now)
                    tap.move(event.rawX,event.rawY,event.eventTime)
                    if(edge==NavEdge.BOTTOM)feedback(bottom.move(x,y,now,event.eventTime))
                    else{
                        gesture.move(x,y,event.eventTime)
                        if(config.getBoolean("feedback",true)&&gesture.backReady()){
                            val id=when(geometry.profile.side(edge)){
                                NavAction.HOME->R.string.nav_feedback_home
                                NavAction.RECENTS->R.string.nav_feedback_recents
                                else->R.string.nav_feedback_back
                            }
                            showFeedback(AppLanguage.text(this,id))
                        }else hideFeedback()
                    }
                }else invalidateStream()
                MotionEvent.ACTION_UP->{
                    if(pointer>=0&&touchOwnership.owns(v)&&event.pointerCount==1&&event.getPointerId(0)==pointer&&usable()){
                        consumeHistory(event,now)
                        val shortTap=tap.up(event.rawX,event.rawY,event.eventTime)
                        val replayEpoch=tapEpoch
                        if(edge==NavEdge.BOTTOM){
                            val panel=switcher
                            if(panel!=null){
                                val target=panel.release(rawX,rawY)
                                if(target===SwitchTarget.Stay){
                                    clearLocal()
                                    touchOwnership.end(view)
                                    pinSwitcher(panel)
                                }else{
                                    finishStream()
                                    if(target !is SwitchTarget.Task || target.action==TaskAction.FOCUS)selectTarget(target)
                                }
                                return@setOnTouchListener true
                            }
                            val result=geometry.profile.feedback(bottom.up(x,y,now,event.eventTime))
                            val card=if(result.phase==BottomPhase.OPEN)cardFor(result.offset)?.takeIf{
                                carouselView?.isAttachedToWindow==true&&carouselView?.presentedPackage==it.packageName
                            } else null
                            finishStream()
                            when(result.phase){
                                BottomPhase.HOME->dispatch(NavAction.HOME)
                                BottomPhase.RECENTS->dispatch(NavAction.RECENTS)
                                BottomPhase.OPEN->dispatch(null,card)
                                else->if(shortTap)relayTap(v,event.rawX,event.rawY,replayEpoch) else Unit
                            }
                        }else{
                            val action=gesture.up(x,y,event.eventTime);finishStream()
                            if(action==NavAction.BACK)dispatch(geometry.profile.side(edge))
                            else if(shortTap)relayTap(v,event.rawX,event.rawY,replayEpoch)
                        }
                    }else finishStream()
                }
                MotionEvent.ACTION_CANCEL->finishStream()
                MotionEvent.ACTION_POINTER_DOWN,MotionEvent.ACTION_POINTER_UP->invalidateStream()
            }
            true
        }
        val params=WindowManager.LayoutParams(if(edge==NavEdge.BOTTOM)width else width.coerceAtLeast(1),height,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM,PixelFormat.TRANSLUCENT).apply{
            this.gravity=gravity
            if(edge==NavEdge.BOTTOM){
                // Keep the handle clear of the mandatory SystemUI navigation strip.
                y=0
                if(Build.VERSION.SDK_INT>=30){
                    setFitInsetsTypes(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.mandatorySystemGestures())
                    setFitInsetsIgnoringVisibility(true)
                }
            }
            title="DP Navigation "+edge.name
        }
        view.addOnAttachStateChangeListener(object:View.OnAttachStateChangeListener{
            override fun onViewAttachedToWindow(v:View){updateAttachedCount()}
            override fun onViewDetachedFromWindow(v:View){
                finishStream()
                // AttachInfo may still be populated during this callback.
                handler.post{
                    if(strips[edge]===v&&ownsService()){
                        updateAttachedCount()
                        scheduleRepair()
                    }
                }
            }
        })
        view.addOnLayoutChangeListener{_,_,_,_,_,_,_,_,_->
            if(pointer>=0&&!sameTouchBounds())invalidateStream()
            updateAttachedCount()
            scheduleRepair()
        }
        strips[edge]=view
        wm.addView(view,params)
    }
    companion object{
        private var owner:NavigationGestureService?=null
        private val homeObservers=linkedSetOf<()->Unit>()
        private var publishedHomeReady=false
        internal fun homeNavigationReady()=owner?.let{
            active&&HomeNavigationPolicy.complete(NavigationPrefs.profile(it))
        }==true
        internal fun observeHomeReadiness(observer:()->Unit){
            if(homeObservers.isEmpty())publishedHomeReady=homeNavigationReady()
            homeObservers.add(observer)
        }
        internal fun removeHomeObserver(observer:()->Unit){homeObservers.remove(observer)}
        internal fun publishHomeReadiness(){
            if(homeObservers.isEmpty())return
            val next=homeNavigationReady()
            if(next==publishedHomeReady)return
            publishedHomeReady=next
            homeObservers.toList().forEach{it()}
        }
        internal fun shortcutRootAvailable() = owner?.shortcutReady() == true
        internal fun adjustLaunchedShortcut(name: android.content.ComponentName, uid: Int): Boolean {
            val service = owner?.takeIf { it.shortcutReady() } ?: return false
            service.adjustShortcut(name,uid)
            return true
        }
        internal fun recoverAfterHomeReturn(){owner?.externalRecovery("HOME returned")}
        // Instrumentation uses this to reproduce WindowManager losing one real overlay.
        internal fun detachZoneForQa(edge:NavEdge):Boolean=owner?.let{service->
            val view=service.strips[edge] ?: return@let false
            runCatching{service.wm.removeViewImmediate(view)}.isSuccess
        }==true
        internal var zoneGeneration=0L;private set
        internal var interruptSequence=0L;private set
        internal var touchDownSequence=0L;private set
        internal var touchCancelSequence=0L;private set
        internal var lastTouchEdge:NavEdge?=null;private set
        /** Query actual window coordinates, including position-only changes after rotation. Main thread only. */
        internal fun currentGeometryReady():Boolean=owner?.let{active&&it.applied==it.geometry()&&it.applied!=null}==true
        internal fun currentSwitcher()=owner?.switcher
        internal fun splitAdvertised()=owner?.windowActions?.canToggleSplit()==true
        internal fun currentFeedbackText():String?=owner?.feedbackText?.text?.toString()
        internal fun availability():NavigationAvailability=owner?.readiness() ?: NavigationAvailability.DISCONNECTED
        internal fun tapAvailable():Boolean=owner?.let{it.usable()&&it.tapEnabled()}==true
        internal fun tapWindowEventsSubscribed():Boolean=owner?.tapEventsReady==true
        internal fun replayInProgress():Boolean=owner?.replaying==true
        internal fun replayDiagnostic():String=owner?.replayStatus ?: "no service"
        internal fun currentIndicatorVisible():Boolean=owner?.bottomIndicator?.visibility==View.VISIBLE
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
        val active:Boolean get()=owner?.let{service->service.usable()&&service.applied?.profile?.edges()?.let{edges->
            edges.isNotEmpty()&&attachedZoneCount==edges.size&&zoneBounds.keys==edges
        }==true}==true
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
        tile.label=AppLanguage.text(this,R.string.nav_title)
        if(Build.VERSION.SDK_INT>=29){
            tile.subtitle=AppLanguage.text(this,NavigationStatusLabels.short(NavigationGestureService.availability()))
        }
        tile.updateTile()
        if(owner===this){
            publishedState=desired
            publishSequence++
        }
    }
}
