// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.Activity
import android.app.AlertDialog
import android.app.WallpaperManager
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.net.Uri
import android.os.Bundle
import android.os.Build
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import android.annotation.SuppressLint
import android.os.Process
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.*
import android.view.inputmethod.InputMethodManager
import android.widget.*
import com.dpsmpx.dplauncher.core.*
import java.util.concurrent.Executors
import org.json.JSONArray

class HomeActivity : Activity() {
    override fun attachBaseContext(newBase:android.content.Context){super.attachBaseContext(AppLanguage.localized(newBase))}
    private lateinit var workspace: Workspace
    private lateinit var store: WorkspaceStore
    private lateinit var launcher: LauncherApps
    private val worker=Executors.newSingleThreadExecutor()
    private val documents by lazy{BackupDocuments(this,store)}
    private val restoreJournal by lazy{RestoreJournal(this,store,documents)}
    private var documentBusy=false
    private var videoConversion:VideoConversion?=null
    private var pendingFormat=InventoryFormat.JSON
    private var pendingScriptImageId:String?=null
    private var updateResumed=false
    private val homeNavigationBarDelegate=lazy{HomeNavigationBar(this,
        {!loadFailed&&!setupPending&&::root.isInitialized&&!searching&&!settings})}
    private val homeNavigationBar by homeNavigationBarDelegate
    private val updateControllerDelegate=lazy{LauncherUpdateController(this,{updateResumed},::documentMessage)}
    private val updateController by updateControllerDelegate
    private val autoPrefs by lazy{AutoBackup.config(this)}
    private val documentWorker=Executors.newSingleThreadExecutor()
    private var catalog=emptyMap<String,List<LauncherActivityInfo>>()
    private var catalogMetadata=emptyList<CatalogItem>()
    private var searchRefresh:((CatalogIconChanges)->Unit)?=null
    // Instrumentation-only, main-thread observer; never records user query text.
    internal var searchPhaseObserverForTest:((Long,Long,Long)->Unit)?=null
    private var searchCancelSubmission:(()->Unit)?=null
    private var searchUndo:((String)->Unit)?=null
    internal fun refreshSearchResults(){refreshSearchResults(CatalogIconChanges.NONE)}
    private fun refreshSearchResults(icons:CatalogIconChanges){searchRefresh?.invoke(icons)}
    private val contactWorker=Executors.newSingleThreadExecutor()
    private var contactSignal:android.os.CancellationSignal?=null
    private var contactPending:Runnable?=null
    private fun cancelContactSearch(){contactPending?.let{handler.removeCallbacks(it)};contactPending=null;contactSignal?.cancel();contactSignal=null}
    private val webWorker=java.util.concurrent.ThreadPoolExecutor(1,1,0L,
        java.util.concurrent.TimeUnit.MILLISECONDS,java.util.concurrent.LinkedBlockingQueue<Runnable>(1))
    private var webRequest:java.util.concurrent.Future<*>?=null
    private var searchCancelWeb:(()->Unit)?=null
    internal var embeddedWebClientForTest:((String,String,String,Int,EmbeddedSearchOptions)->EmbeddedSearchResponse)?=null
    private fun interruptEmbeddedWeb(){
        webRequest?.cancel(true);webRequest=null;webWorker.purge()
    }
    private fun cancelEmbeddedWeb(){
        interruptEmbeddedWeb()
        searchCancelWeb?.invoke()
    }
    private val embeddedSettings by lazy{EmbeddedSearchSettings(this,contactPrefs)}
    private val embeddedDialogs by lazy{EmbeddedFilterDialogs(this,embeddedSettings,::text,::dp)}
    private fun embeddedEndpoint()=embeddedSettings.embeddedEndpoint()
    private fun embeddedOptions()=embeddedSettings.embeddedOptions()
    private fun embeddedPeriodLabel(period:EmbeddedPeriod)=embeddedSettings.embeddedPeriodLabel(period)
    private fun embeddedSafeLabel(safe:EmbeddedSafeSearch)=embeddedSettings.embeddedSafeLabel(safe)
    private fun embeddedCategoryLabel(category:EmbeddedCategory)=embeddedSettings.embeddedCategoryLabel(category)
    private val hiddenSearchDelegate=lazy{SearchHidden(this)}
    private val hiddenSearch by hiddenSearchDelegate
    private val contactPrefs by lazy{getSharedPreferences("contact_search",MODE_PRIVATE)}
    private fun contactsEnabled()=contactPrefs.getBoolean("enabled",false)
    private fun webSearchEnabled()=contactPrefs.getBoolean("web",true)
    private fun webEngine()=WebSearchEngine.fromStored(prefs.getString("webSearchEngine",null))
    private fun searchOrder()=SearchOrder.fromStored(prefs.getString("searchOrder",null))
    private fun searchOrderLabel(order:SearchOrder)=searchDialogs.orderLabel(order)
    private val searchDialogs by lazy{SearchSettingsDialogs(this,::dp,::text)}
    private val recommendationDialogs by lazy{RecommendationDialogs(this)}
    private val localSearchIndex=LocalSearchIndex()
    private val activityCreatedAt=SystemClock.elapsedRealtime()
    private var traceStartup=false
    private var startupStorageMs=0L
    private var startupInitialUiMs=0L
    private var startupCatalogMs=0L
    private var startupReconcileMs=0L
    private var startupRenderMs=0L
    private var startupRenderTiming:DesktopRenderTiming?=null
    private var startupUpdateHistoryMs=0L
    private var startupPinMs=0L
    private var startupBackupScheduleMs=0L
    private var startupResumeMs:Long?=null
    private var startupCatalogDetail=LongArray(5)
    private var startupCatalogTiming:CatalogStartupTiming?=null
    private val loadingPass=LoadingPass()
    private var startupAttempts:CatalogAttempts?=null
    private var homeFrameProbe:HomeFrameProbe?=null
    private var plannedFromLoading=false
    private fun stopHomeFrameProbe(){
        homeFrameProbe?.close()
        homeFrameProbe=null
    }
    internal fun loadingFrameForTest()=firstReadyMs?.let { ms ->
        loadingPass.frame?.record()?.let { "ready_ms=$ms $it" }
    }
    private var lastCategoryLookup:OfflineCategories.LookupStats?=null
    private val categoryLookupSamples=PerfSamples()
    private var firstReadyMs:Long?=null
    private val profileCatalog by lazy{ProfileCatalog(this,launcher)}
    private var scanScopes=emptySet<String>()
    private var profileSummary=ProfileScanSummary()
    private var profileScanCompleted=false
    private val temporarilyUnavailable=mutableSetOf<String>()
    private var profileReceiverRegistered=false
    private val profileReceiver=object:android.content.BroadcastReceiver(){
        override fun onReceive(context:android.content.Context?,intent:Intent?){
            markCatalogDirty();hideSecondaryUntilScan();refresh()
        }
    }
    private fun hideSecondaryUntilScan(){
        if(!::workspace.isInitialized)return
        workspace.visibleProfileApps=emptySet()
        profileScanCompleted=false
        catalog=catalog.filterKeys{!ProfileIdentity.secondary(it)}
        catalogMetadata=catalogMetadata.filterNot{ProfileIdentity.secondary(it.id)}
        // Profile visibility changes must not expose stale secondary icons.
        // Personal icon states remain valid until a global resource invalidation.
        for(id in iconCache.snapshot().keys)if(ProfileIdentity.secondary(id))iconCache.remove(id)
        refreshSearchResults()
        if(ready&&!settings&&!searching){finishGesture();render()}
    }
    private var currentFolder=Workspace.ROOT
    private var searching=false
    private var searchField:EditText?=null
    private var settings=false
    private var ready=false
    private var startedExternal=false
    private var loadFailed=false
    private var callbackRegistered=false
    private var platformBack:OnBackInvokedCallback?=null
    private val systemUsage by lazy { SystemUsage(this) }
    private val usageConsent=UsageConsentState()
    private val usageSnapshot get()=usageConsent.snapshot
    private var usageResumedOnce=false
    private lateinit var root: LinearLayout
    private val workspaceViewport=WorkspaceViewport()
    private var renderedDesktopArea:Pair<Int,Int>?=null
    private var viewportCheckPending:LinearLayout?=null
    private lateinit var surface: FrameLayout
    private lateinit var wallpaperLayer: FrameLayout
    private data class HomeWallpaperKey(val video:String?,val inside:Boolean,val systemVideo:Boolean)
    private var wallpaperKey:HomeWallpaperKey?=null
    private var homeVideo:VideoWallpaperView?=null
    private var homeScript:DpWallpaperView?=null
    private var homeVideoTint:View?=null
    private val cells=linkedMapOf<Int,View>()
    private var cellEntries=emptyMap<Int,Entry>()
    private var gridScroll: ScrollView?=null
    private var widgetScrollGrid:WidgetScrollGrid?=null
    private var recycledGrid:GridView?=null
    private val catalogEpoch=CatalogScanEpoch()
    private var catalogDirty=true
    private var iconChanges=CatalogIconChanges.FULL
    private fun markCatalogDirty(){
        catalogEpoch.invalidate()
        catalogDirty=true
        iconChanges=CatalogIconChanges.FULL
    }
    private val renderSamples=PerfSamples()
    private val wallpaperTiming=FrameTiming()
    private val firstFolderSamples=PerfSamples()
    private val repeatFolderSamples=PerfSamples()
    private val seenFolders=LinkedHashSet<String>()
    private var lastRenderedFolder:String?=null
    private val searchSamples=PerfSamples()
    private val scanSamples=PerfSamples()
    private val reconcileSamples=PerfSamples()
    private val usageStore by lazy{LauncherUsageStore(prefs)}
    private val searchStore by lazy{LauncherSearchStore(prefs)}
    private val dockIdsPreference=RawPreferenceSnapshot<List<String>>()
    private val dockModePreference=RawPreferenceSnapshot<DockMode>()
    private val badgeModePreference=RawPreferenceSnapshot<BadgeMode>()
    private val usageMergeCache=UsageSnapshotCache()
    private var reconcileNoOps=0L
    private var createdCells=0L
    private var reusedCells=0L
    private var dockView:View?=null
    private val widgetShelf by lazy{WidgetShelf(this,::scheduleWidgetProviderRefresh)}
    private val widgetDialogs by lazy{WidgetDialogs(this,{workspace.locked},::dp,widgetShelf::label,widgetShelf::savedProviderName)}
    private var renderedWidgets:Map<Int,com.dpsmpx.dplauncher.core.WidgetPresentation> = emptyMap()
    private val widgetProviderRefresh=Runnable{
        if(!activityStarted||isDestroyed||isFinishing||loadFailed||!ready||setupPending||
            searching||settings||currentFolder!=Workspace.ROOT)return@Runnable
        val live=widgetShelf.presentation()
        if(live==renderedWidgets)return@Runnable
        if(tracking||drag!=null||quickFolder!=null||inlineSession.active){
            // Preserve a live editor/gesture; its existing deferred refresh will render.
            markCatalogDirty();refreshAfterGesture=true
        }else render(preserveGrid=true)
    }
    private fun scheduleWidgetProviderRefresh(){
        handler.removeCallbacks(widgetProviderRefresh)
        handler.post(widgetProviderRefresh)
    }
    private var widgetView:View?=null
    private val inlineWidgetViews=mutableListOf<View>()
    private val folderPanelViews=linkedMapOf<String,FolderPanelView>()
    private val inlineWidgetHosts=mutableMapOf<Int,View>()
    private var widgetPress:Runnable?=null
    private var widgetPressX=0f
    private var widgetPressY=0f
    private var widgetPressClaimed=false
    private fun cancelWidgetPress(){widgetPress?.let{handler.removeCallbacks(it)};widgetPress=null}
    private val inlineSession=InlineEditorSession()
    private var activityStarted=false
    private fun contentPadding(insets:WindowInsets?,desktop:Boolean):Rect{
        val bars=displayInsets(insets,desktop)
        val (left,right)=if(desktop)edgePadding(insets) else (bars.left+dp(6) to bars.right+dp(6))
        // HOME owns stable bar padding. A transient search IME must not also
        // change the desktop's padding; adjustResize is reflected in actual root size.
        val bottom=if(desktop)bars.bottom else maxOf(bars.bottom,insets?.let(PlatformWindow::keyboardBottom) ?: 0)
        return Rect(left,bars.top+dp(6),right,bottom+dp(6))
    }
    private fun paddedArea(metrics:PlatformWindow.Geometry,pad:Rect)=
        metrics.bounds.width()-pad.left-pad.right to metrics.bounds.height()-pad.top-pad.bottom
    private fun workspaceEstimate():Pair<Int,Int>{
        val metrics=PlatformWindow.current(this)
        return paddedArea(metrics,contentPadding(metrics.insets,true))
    }
    private fun workspaceArea(cell:Int,estimate:Pair<Int,Int> = workspaceEstimate()):Pair<Int,Int>{
        val (w,h)=workspaceViewport.resolve(estimate)
        return w to h-dockHeight(cell)
    }
    private fun measuredWorkspace(view:LinearLayout):Pair<Int,Int>?{
        if(!view.isLaidOut||view.isLayoutRequested||view.rootWindowInsets==null)return null
        val w=view.width-view.paddingLeft-view.paddingRight
        val h=view.height-view.paddingTop-view.paddingBottom
        return (w to h).takeIf{w>0&&h>0}
    }
    private fun scheduleViewportCheck(view:LinearLayout){
        if(view!==root||renderedDesktopArea==null||viewportCheckPending===view)return
        viewportCheckPending=view
        fun check(framesLeft:Int){
            // A replaced root may still have a posted callback. Never clear
            // another root's pending measurement or render from its geometry.
            if(viewportCheckPending!==view)return
            if(isDestroyed||isFinishing||view!==root||searching||settings||currentFolder!=Workspace.ROOT){
                viewportCheckPending=null;return
            }
            val planned=renderedDesktopArea
            val actual=measuredWorkspace(view)
            if(planned!=null&&actual==null&&framesLeft>0){
                // Insets/layout may still be pending when the first post runs.
                // A same-size relayout does not guarantee another layout callback.
                if(view.rootWindowInsets==null)view.requestApplyInsets()
                view.postOnAnimation{check(framesLeft-1)}
                return
            }
            viewportCheckPending=null
            if(planned==null||actual==null)return
            val estimate=workspaceEstimate()
            workspaceViewport.observe(estimate,actual)
            val corrected=actual.first to actual.second-dockHeight()
            if(corrected==planned||drag!=null||inlineSession.active)return
            android.util.Log.i("DPLauncherPerf","desktop_viewport planned=${planned.first}x${planned.second} actual=${corrected.first}x${corrected.second}")
            render(true)
        }
        view.post{check(4)}
    }
    internal fun desktopViewportSettledForTest():Boolean{
        if(!::root.isInitialized||viewportCheckPending===root)return false
        val actual=measuredWorkspace(root) ?: return false
        return renderedDesktopArea==(actual.first to actual.second-dockHeight())
    }
    internal fun desktopViewportDiagnosticForTest():String{
        if(!::root.isInitialized)return "no root"
        return "planned=$renderedDesktopArea measured=${measuredWorkspace(root)} estimate=${workspaceEstimate()} "+
            "root=${root.width}x${root.height} padding=${root.paddingLeft},${root.paddingTop},${root.paddingRight},${root.paddingBottom} "+
            "laidOut=${root.isLaidOut} layoutRequested=${root.isLayoutRequested} insets=${root.rootWindowInsets!=null} "+
            "pending=${viewportCheckPending===root} dock=${dockHeight()} folder=$currentFolder searching=$searching settings=$settings "+
            "ready=$ready refreshing=$refreshing dirty=$catalogDirty"
    }
    private fun widgetTile(record:WidgetRecord,info:android.appwidget.AppWidgetProviderInfo,cell:Int):WidgetTile{
        val targetWidth=if(Build.VERSION.SDK_INT>=31&&info.targetCellWidth>0)dp(cell)*info.targetCellWidth.coerceAtMost(100) else 0
        val targetHeight=if(Build.VERSION.SDK_INT>=31&&info.targetCellHeight>0)dp(cell)*info.targetCellHeight.coerceAtMost(100) else 0
        val minimumWidth=maxOf(info.minWidth,targetWidth)
        val minimumHeight=maxOf(info.minHeight,targetHeight)
        val preferred=if(info.resizeMode and android.appwidget.AppWidgetProviderInfo.RESIZE_VERTICAL!=0)dp(record.height(orientation())) else minimumHeight
        return WidgetTile(record.id,record.half(orientation()),minimumWidth,minimumHeight,preferred,record.slot(orientation()),record.span(orientation()))
    }
    private fun widgetTiles(records:List<WidgetRecord>,cell:Int):List<WidgetTile>{
        if(records.isEmpty())return emptyList()
        val info=widgetShelf.bindings().associate{it.record.id to it.info}
        return records.mapNotNull{record->info[record.id]?.let{widgetTile(record,it,cell)}}
    }
    private fun widgetPlanner(cell:Int=cellDp())=DesktopWidgetPlanner(
        workspace,orientation(),fixedRequested(),dp(cell),dp(96),dp(320))
    private fun widgetDesktop(w:Int,h:Int,cell:Int,tiles:List<WidgetTile>):WidgetDesktopLayout=
        widgetPlanner(cell).desktop(w,h,tiles)
    private fun panelMetrics(layout:WidgetDesktopLayout)=widgetPlanner().panelMetrics(layout)
    private fun panelPlan(layout:WidgetDesktopLayout)=widgetPlanner().panelPlan(layout)
    private fun widgetChangeAllowed(before:WidgetDesktopLayout,after:WidgetDesktopLayout,expected:Set<Int>,
        editedId:Int?=null,requireShelf:Boolean=false)=
        widgetPlanner().changeAllowed(before,after,expected,editedId,requireShelf)
    private fun widgetDesktop(w:Int,h:Int,cell:Int)=widgetDesktop(w,h,cell,widgetTiles(widgetShelf.records(),cell))
    private fun widgetFits(records:List<WidgetRecord>,extra:WidgetTile?=null,replacement:Int?=null):Boolean{
        val (w,h)=workspaceArea(cellDp())
        val current=widgetTiles(records,cellDp())
        val tiles=if(replacement==null)current+listOfNotNull(extra) else{
            if(extra==null||records.none{it.id==replacement}||current.any{it.id==replacement})return false
            val byId=current.associateBy{it.id}
            records.mapNotNull{if(it.id==replacement)extra else byId[it.id]}
        }
        val before=widgetDesktop(w,h,cellDp(),current)
        return widgetChangeAllowed(before,widgetDesktop(w,h,cellDp(),tiles),tiles.map{it.id}.toSet())
    }
    private val badgeRefresh=Runnable{
        if(!isDestroyed&&::surface.isInitialized)invalidateIcons(surface)
    }
    private val badgeObserver:()->Unit={
        handler.removeCallbacks(badgeRefresh)
        handler.post(badgeRefresh)
    }
    private var lightBars=false
    private var settingsBody:LinearLayout?=null
    private val settingsMaterial by lazy { DpMaterial(this) }
    private var rootCapacity=Int.MAX_VALUE
    internal val folderArtwork=FolderArtworkCache()
    private val iconCache=LruCache<String,Drawable.ConstantState>(192)
    private val pinnedIconCache=LruCache<String,Drawable.ConstantState>(64)
    private var iconHitBaseline=0
    private var iconMissBaseline=0
    private var pinnedHitBaseline=0
    private var pinnedMissBaseline=0
    private var catalogDeltaCount=0L
    private var iconSelectiveRemovals=0L
    private fun resetIconDiagnostics(){
        iconHitBaseline=iconCache.hitCount();iconMissBaseline=iconCache.missCount()
        pinnedHitBaseline=pinnedIconCache.hitCount();pinnedMissBaseline=pinnedIconCache.missCount()
        catalogDeltaCount=0;iconSelectiveRemovals=0
    }
    private var iconPack:IconPack?=null
    private var loadedIconPackId=""
    private var individualIcons=emptyMap<String,IconOverride>()
    private var individualPacks=emptyMap<String,IconPack>()
    private fun overrideRaw()=prefs.getString("iconOverrides","{}").orEmpty()
    private fun selectedIconPack()=prefs.getString("iconPack","") ?: ""
    private var cellParent=Workspace.ROOT
    private val handler=Handler(Looper.getMainLooper())
    private val packageRefreshBatch=CatalogRefreshBatch()
    internal var catalogRefreshTraceForTest:CatalogRefreshTrace?=null
    // Only the guarded live instrumentation test can attach a trace and
    // request the unbatched reference. No setting or persistent override.
    internal var immediateCatalogReferenceForTest=false
    internal fun catalogSettledForTest()=ready&&!refreshing&&!packageRefreshBatch.hasDeferredRefresh&&!catalogDirty&&packageRefreshBatch.deadline==null
    private val packageRefreshTask=object:Runnable{
        override fun run(){
            val deadline=packageRefreshBatch.deadline?:return
            if(packageRefreshBatch.consumeIfDue(SystemClock.uptimeMillis()))refresh()
            else handler.postAtTime(this,deadline)
        }
    }
    private fun schedulePackageRefresh(){
        if(loadFailed||isDestroyed||!callbackRegistered||setupPending)return
        if(packageRefreshBatch.deadline!=null)catalogRefreshTraceForTest?.merged()
        val deadline=packageRefreshBatch.offer(SystemClock.uptimeMillis())
        handler.removeCallbacks(packageRefreshTask)
        handler.postAtTime(packageRefreshTask,deadline)
    }
    private fun cancelPackageRefresh(){
        if(packageRefreshBatch.deadline==null)return
        packageRefreshBatch.clear()
        handler.removeCallbacks(packageRefreshTask)
    }
    private var downX=0f; private var downY=0f
    private var downAt=0L
    private var pointer=-1
    private var downEntry:Entry?=null
    private var gestureClaimed=false
    private var tracking=false
    private var swallowGestureTail=false
    private var hold:Runnable?=null
    private var drag:Entry?=null
    private var quickFolder:Entry?=null
    private var expanded=false
    private var overlay:FrameLayout?=null
    private var floating:ImageView?=null
    private var hint:TextView?=null
    private var folderScroll:ScrollView?=null
    private var quickGrid:GridView?=null
    private var quickEntries=emptyList<Entry>()
    private var quickTick:Runnable?=null
    private var downBlank=false
    private var swipeOriginX=0f
    private var lastX=0f; private var lastY=0f
    private data class Target(val type:String,val id:String="",val slot:Int=-1,val activity:Int=-1)
    private val targets=linkedMapOf<View,Target>()
    private var hovered:Target?=null
    private var hoverAt=0L
    private val hoverTick=object:Runnable{
        override fun run(){
            if(drag==null)return
            // Preserve stationary hover time and edge scrolling.
            if(!scrollAtEdge(folderScroll,lastX,lastY)){
                if(recycledGrid!=null)scrollAdapterAtEdge(recycledGrid,lastX,lastY)
                else scrollAtEdge(gridScroll,lastX,lastY)
            }
            updateDrag(lastX,lastY,false)
            if(drag!=null)handler.postDelayed(this,60)
        }
    }
    private val hitScratch=android.graphics.RectF()
    private var highlighted:View?=null
    private var originalBackground:android.graphics.drawable.Drawable?=null
    private var refreshAfterGesture=false
    private val prefs by lazy { getSharedPreferences("ui",MODE_PRIVATE) }
    private var setupPending=false
    private fun openSetup(){
        setupPending=true
        startActivityForResult(Intent(this,SetupActivity::class.java),SetupActivity.REQUEST)
    }
    private val backupSettingsListener=android.content.SharedPreferences.OnSharedPreferenceChangeListener{_,key->
        if(BackupDocuments.isPortableSetting(key))runCatching{AutoBackup.changed(this)}
        if(key==null||key=="systemUsage"){
            invalidateSystemUsage()
        }
    }
    private fun dp(v:Int)=(v*resources.displayMetrics.density+.5f).toInt()
    private fun orientation()=if(prefs.getBoolean("independentLayout",true)&&resources.configuration.orientation==Configuration.ORIENTATION_LANDSCAPE) Orientation.LANDSCAPE else Orientation.PORTRAIT
    private fun cellDp()=prefs.getInt("cellDp",48).coerceIn(40,72)
    private fun iconDp()=prefs.getInt("iconDp",32).coerceIn(20,40)
    private fun fixedRequested()=prefs.getBoolean("fixedDesktop",false)
    private fun edgePadding(insets:WindowInsets?):Pair<Int,Int>{
        val bars=PlatformWindow.bars(this,insets,false)
        val gestures=PlatformWindow.gestures(insets)
        val auto=prefs.getBoolean("edgeAuto",true)
        val left=WorkspaceGeometry.edge(dp(6),gestures.left,dp(prefs.getInt("edgeLeft",12).coerceIn(0,48)),auto)
        val right=WorkspaceGeometry.edge(dp(6),gestures.right,dp(prefs.getInt("edgeRight",12).coerceIn(0,48)),auto)
        return maxOf(left,bars.left+dp(6)) to maxOf(right,bars.right+dp(6))
    }
    private fun hideStatus()=prefs.getBoolean("hideStatus",false)
    private fun displayInsets(insets:WindowInsets?,desktop:Boolean)=PlatformWindow.bars(this,insets,desktop&&hideStatus())
    private fun applyOrientation(){
        val desired=when(prefs.getString("orientationMode","AUTO")){
            "PORTRAIT"->android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            "LANDSCAPE"->android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            else->android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        if(requestedOrientation!=desired)requestedOrientation=desired
    }
    private fun activeSolid():Int?=if(prefs.getBoolean("dpWallpaperInside",false))DpWallpaperSettings.solid(this) else null
    private fun backgroundTint():Int{
        val alpha=prefs.getInt("wallpaperDim",50).coerceIn(0,100)*255/100
        val rgb=when(prefs.getString("workspaceTint","SLATE")){
            "BLACK"->0x000000
            "BLUE"->0x142C48
            "GREEN"->0x15382C
            else->0x202A34
        }
        return (alpha shl 24) or rgb
    }
    private fun dockEnabled()=prefs.getBoolean("dockEnabled",false)
    private fun dockMode()=dockModePreference.get(
        runCatching{prefs.getString("dockMode","MANUAL")}.getOrNull() ?: "MANUAL"){raw->
        runCatching{DockMode.valueOf(raw)}.getOrDefault(DockMode.MANUAL)
    }
    private fun dockIds():List<String> = dockIdsPreference.get(
        runCatching{prefs.getString("dockIds","[]")}.getOrNull() ?: "[]"){raw->
        val a=runCatching{JSONArray(raw)}.getOrDefault(JSONArray())
        java.util.Collections.unmodifiableList((0 until a.length()).asSequence().map{a.optString(it)}.filter{it.isNotBlank()}.distinct().take(12).toList())
    }
    private fun dockHeight(cell:Int=cellDp())=if(dockEnabled())dp(cell+8) else 0
    private fun badgeMode()=badgeModePreference.get(
        runCatching{prefs.getString("badgeMode","OFF")}.getOrNull() ?: "OFF"){raw->
        runCatching{BadgeMode.valueOf(raw)}.getOrDefault(BadgeMode.OFF)
    }
    private fun invalidateIcons(view:View){
        if(view is BadgeIcon){
            val description=iconDescription(view.entry)
            if(!android.text.TextUtils.equals(view.contentDescription,description))view.contentDescription=description
            view.invalidate()
        }
        else if(view is ViewGroup){
            if(view is FolderPanelView)view.refreshHighlight()
            for(i in 0 until view.childCount)invalidateIcons(view.getChildAt(i))
        }
    }
    private fun gridMetrics(cell:Int=cellDp()):GridMetrics{
        val (w,h)=workspaceArea(cell)
        return widgetDesktop(w,h,cell).metrics
    }
    private fun geometry(cell:Int=cellDp()):Pair<Int,Int> = gridMetrics(cell).let{it.columns to it.capacity}
    private fun capacityFor(folder:String)=if(folder==Workspace.ROOT)rootCapacity else Int.MAX_VALUE
    private fun packageCatalogChanged(packages:List<String>,user:android.os.UserHandle,available:Boolean?=null,coalesce:Boolean=false){
        val scope=profileCatalog.scope(user)
        if(scope==null)markCatalogDirty()
        else{
            catalogEpoch.invalidate()
            val ids=packages.map{scope+it}
            for(id in ids){
                if(available==true)temporarilyUnavailable.remove(id)
                else if(available==false)temporarilyUnavailable.add(id)
                if(iconCache.remove(id)!=null)iconSelectiveRemovals++
            }
            iconChanges=iconChanges.merge(CatalogIconChanges.forIds(ids))
            catalogDirty=true
        }
        // A pinned icon can change independently of the launcher activity.
        if(user==Process.myUserHandle())pinnedIconCache.evictAll()
        if(available==false&&user!=Process.myUserHandle())hideSecondaryUntilScan()
        // Invalidation happens immediately above. Only personal additions and
        // changes can wait for a bounded burst window; removals and unavailable
        // or secondary-profile events must request a scan immediately.
        val canBatch=coalesce&&scope==ProfileIdentity.PERSONAL&&available!=false
        catalogRefreshTraceForTest?.event(packages,canBatch)
        if(canBatch&&!(catalogRefreshTraceForTest!=null&&immediateCatalogReferenceForTest))schedulePackageRefresh()
        else refresh()
    }
    private val callback=object: LauncherApps.Callback(){
        override fun onShortcutsChanged(packageName:String,shortcuts:MutableList<android.content.pm.ShortcutInfo>,user:android.os.UserHandle){
            if(user!=Process.myUserHandle()||!::workspace.isInitialized)return
            pinnedIconCache.evictAll()
            if(workspace.snapshot().any{it.kind==Kind.PINNED&&it.publisher==packageName})packageCatalogChanged(listOf(packageName),user)
        }
        override fun onPackageAdded(packageName:String,user:android.os.UserHandle){packageCatalogChanged(listOf(packageName),user,true,coalesce=true)}
        override fun onPackageRemoved(packageName:String,user:android.os.UserHandle){packageCatalogChanged(listOf(packageName),user,true)}
        override fun onPackageChanged(packageName:String,user:android.os.UserHandle){packageCatalogChanged(listOf(packageName),user,coalesce=true)}
        override fun onPackagesAvailable(packageNames:Array<out String>,user:android.os.UserHandle,replacing:Boolean){packageCatalogChanged(packageNames.asList(),user,true,coalesce=true)}
        override fun onPackagesUnavailable(packageNames:Array<out String>,user:android.os.UserHandle,replacing:Boolean){packageCatalogChanged(packageNames.asList(),user,false)}
    }
    override fun onCreate(state:Bundle?){
        val themeWasLight=getSharedPreferences("ui",MODE_PRIVATE).getString("uiTheme","DARK")=="LIGHT"
        if(themeWasLight)setTheme(R.style.AppThemeLight)
        super.onCreate(state)
        // Keep the user-visible readiness counter on all builds. Per-label
        // clocks, CPU probes and per-frame logging belong to debug builds.
        traceStartup=applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0
        pendingFormat=runCatching{InventoryFormat.valueOf(state?.getString("inventoryFormat") ?: "JSON")}.getOrDefault(InventoryFormat.JSON)
        pendingScriptImageId=state?.getString("pendingScriptImageId")
        if(Build.VERSION.SDK_INT>=33){
            val callback=OnBackInvokedCallback{handleBack()}
            platformBack=callback
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT,callback)
        }
        window.setFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER,WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        PlatformWindow.prepare(this)
        launcher=getSystemService(LauncherApps::class.java)
        store=WorkspaceStore(this)
        val storageStart=SystemClock.elapsedRealtime()
        try{
            val recovered=restoreJournal.recover(prefs)
            workspace=store.load()
            if(recovered){
                documentMessage(R.string.import_recovered)
                val expectedLight=prefs.getString("uiTheme","DARK")=="LIGHT"
                if(expectedLight!=themeWasLight){recreate();return}
            }
        }catch(e:Exception){
            loadFailed=true
            setContentView(TextView(this).apply{text=getString(R.string.recovery_required)})
            return
        }
        startupStorageMs=SystemClock.elapsedRealtime()-storageStart
        launcher.registerCallback(callback)
        prefs.registerOnSharedPreferenceChangeListener(backupSettingsListener)
        callbackRegistered=true
        val profileFilter=android.content.IntentFilter().apply{
            addAction(Intent.ACTION_MANAGED_PROFILE_AVAILABLE)
            addAction(Intent.ACTION_MANAGED_PROFILE_UNAVAILABLE)
            addAction(Intent.ACTION_MANAGED_PROFILE_REMOVED)
            addAction(Intent.ACTION_MANAGED_PROFILE_ADDED)
            addAction(Intent.ACTION_USER_UNLOCKED)
        }
        if(Build.VERSION.SDK_INT>=33)registerReceiver(profileReceiver,profileFilter,RECEIVER_EXPORTED)
        else registerReceiver(profileReceiver,profileFilter)
        profileReceiverRegistered=true
        NotificationBadges.observe(badgeObserver)
        // The recovered settings and package callbacks are already in place.
        // The worker can scan while the main thread builds the first frame;
        // its UI completion is posted and cannot run before onCreate returns.
        val firstSetup=SetupPolicy.shouldOffer(workspace.initialized,SetupActivity.completed(this),
            intent?.action==Intent.ACTION_MAIN,state?.getBoolean("setupPending")==true)
        setupPending=firstSetup
        if(!firstSetup)refresh()
        val initialUiStart=SystemClock.elapsedRealtime()
        val savedWidgetSequence=state?.getInt("pendingWidgetSequence",-1)?.takeIf{it>=0}
        widgetShelf.recover(state?.getInt("pendingWidgetId",-1) ?: -1,savedWidgetSequence,state!=null)
        applyOrientation()
        if(state?.getBoolean("searchOpen")==true)search(
            state.getString("searchQuery").orEmpty(),
            state.getInt("searchSelectionStart",-1),
            state.getInt("searchSelectionEnd",-1)
        ) else render()
        startupInitialUiMs=SystemClock.elapsedRealtime()-initialUiStart
        val updateStart=SystemClock.elapsedRealtime()
        updateController.observeInstalled()
        startupUpdateHistoryMs=SystemClock.elapsedRealtime()-updateStart
        val pinStart=SystemClock.elapsedRealtime()
        receivePin(intent)
        startupPinMs=SystemClock.elapsedRealtime()-pinStart
        val backupStart=SystemClock.elapsedRealtime()
        runCatching{AutoBackup.schedule(this)}
        startupBackupScheduleMs=SystemClock.elapsedRealtime()-backupStart
        if(firstSetup&&state?.getBoolean("setupPending")!=true)openSetup()
    }
    override fun onStart(){super.onStart();activityStarted=true;if(!loadFailed&&widgetShelf.hasWork())widgetShelf.start()}
    override fun onStop(){activityStarted=false;handler.removeCallbacks(widgetProviderRefresh);widgetShelf.stop();super.onStop()}
    override fun onResume(){
        val resumeStart=SystemClock.elapsedRealtime()
        try{
            super.onResume();folderArtwork.resume();updateResumed=true; pinnedIconCache.evictAll(); if(!loadFailed && ::workspace.isInitialized){
        if(setupPending)return
        if(activityStarted&&widgetShelf.hasWork()&&!widgetShelf.isListening())widgetShelf.start()
        if(widgetShelf.hasWork()||renderedWidgets.isNotEmpty())scheduleWidgetProviderRefresh()
        updateController.resumeEligible()
        NotificationBadges.refresh()
        // A trip to Settings can revoke and regrant AppOps without an observable
        // denied state. Never show the previous system projection on return.
        val usageEnabled=prefs.getBoolean("systemUsage",false)
        val usageReturn=usageResumedOnce&&usageEnabled
        usageResumedOnce=true
        if(usageReturn||!usageEnabled||!systemUsage.allowed()){
            val hadUsage=usageSnapshot.isNotEmpty()
            invalidateSystemUsage()
            if(hadUsage&&!settings&&!searching&&dockEnabled()&&dockMode()!=DockMode.MANUAL)render(preserveGrid=true)
        }
        if(::surface.isInitialized)invalidateIcons(surface)
        if(systemVideoWasActive!=systemVideoActive()&&!settings&&!searching)render()
        if(startedExternal){startedExternal=false;returnHome()}
        if(searching)refreshSearchResults()
        if(ready){
            if(prefs.getBoolean("otherProfiles",false)){
                markCatalogDirty();hideSecondaryUntilScan();refresh()
            }else if(catalogDirty||prefs.getBoolean("systemUsage",false)||
                SystemClock.elapsedRealtime()-lastCatalogScan>=30000L)refresh()
        }else if(usageReturn&&refreshing)refresh()
            }
        }finally{
            if(!loadFailed&&!setupPending){
                NavigationGestureService.recoverAfterHomeReturn()
                if(Build.VERSION.SDK_INT>=29)homeNavigationBar.resume()
            }
            if(startupResumeMs==null)startupResumeMs=SystemClock.elapsedRealtime()-resumeStart
        }
    }
    private fun returnHome(){
        val needsRender=!::surface.isInitialized||currentFolder!=Workspace.ROOT||searching||settings||
            dockEnabled()&&dockMode()!=DockMode.MANUAL
        currentFolder=Workspace.ROOT
        if(needsRender)render() else syncHomeWallpaper(true)
    }
    override fun onNewIntent(intent:Intent){
        super.onNewIntent(intent)
        if(!loadFailed){finishGesture();returnHome();receivePin(intent)}
        if(updateResumed&&homeNavigationBarDelegate.isInitialized())homeNavigationBar.sync(force=true)
    }
    override fun onWindowFocusChanged(hasFocus:Boolean){
        super.onWindowFocusChanged(hasFocus)
        if(homeNavigationBarDelegate.isInitialized())homeNavigationBar.sync(force=hasFocus)
        if(hasFocus&&::root.isInitialized)scheduleViewportCheck(root)
    }
    override fun onPause(){ if(homeNavigationBarDelegate.isInitialized())homeNavigationBar.pause(); cancelWidgetPress();widgetPressClaimed=false;flushFolderPanels();updateResumed=false;searchCancelSubmission?.invoke();cancelContactSearch();cancelEmbeddedWeb();closeInlineEditor(false);clearGesture(); super.onPause() }
    // ConstantState cache is expendable; attached ImageViews retain their own drawables.
    // UI_HIDDEN alone is not memory pressure and should not penalize ordinary HOME return.
    private fun releaseSearchIndex(){
        localSearchIndex.clear()
        usageStore.clearCaches();usageMergeCache.clear()
        searchStore.clearCaches()
        dockIdsPreference.clear();dockModePreference.clear();badgeModePreference.clear()
        if(hiddenSearchDelegate.isInitialized())hiddenSearch.clearCache()
    }
    private fun releaseWorkspaceProjections(){
        if(::workspace.isInitialized)workspace.releaseProjections()
        widgetScrollGrid?.releasePool()
    }
    @Suppress("DEPRECATION")
    override fun onTrimMemory(level:Int){
        super.onTrimMemory(level)
        when {
            level>=android.content.ComponentCallbacks2.TRIM_MEMORY_MODERATE||
                level==android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> {
                folderArtwork.release();iconCache.evictAll();pinnedIconCache.evictAll();releaseSearchIndex();releaseWorkspaceProjections();OfflineCategories.clearCache()
            }
            level>=android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND||
                level==android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> {
                folderArtwork.release();iconCache.trimToSize(48);pinnedIconCache.trimToSize(16);releaseSearchIndex();releaseWorkspaceProjections();OfflineCategories.clearCache()
            }
            // New Android versions primarily deliver UI_HIDDEN. Release only a
            // large, inactive search index; retain icon cache for normal HOME return.
            level==android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN&&
                !searching&&localSearchIndex.entryCount>=500 -> releaseSearchIndex()
        }
    }
    @Suppress("DEPRECATION")
    override fun onLowMemory(){
        super.onLowMemory()
        folderArtwork.release();iconCache.evictAll();pinnedIconCache.evictAll();releaseSearchIndex();releaseWorkspaceProjections();OfflineCategories.clearCache()
    }
    override fun onDestroy(){ stopHomeFrameProbe();folderArtwork.release();if(homeNavigationBarDelegate.isInitialized())homeNavigationBar.pause();closeInlineEditor(false);cancelPackageRefresh();widgetScrollGrid?.releasePool();cancelContactSearch();cancelEmbeddedWeb();webWorker.shutdownNow();videoConversion?.close();videoConversion=null; if(profileReceiverRegistered)unregisterReceiver(profileReceiver); NotificationBadges.unobserve(badgeObserver); if(Build.VERSION.SDK_INT>=33)platformBack?.let{onBackInvokedDispatcher.unregisterOnBackInvokedCallback(it)}; handler.removeCallbacksAndMessages(null); if(callbackRegistered){launcher.unregisterCallback(callback);prefs.unregisterOnSharedPreferenceChangeListener(backupSettingsListener)}; worker.shutdownNow(); contactWorker.shutdownNow(); documentWorker.shutdownNow();if(updateControllerDelegate.isInitialized())updateController.close(); super.onDestroy() }

    private var refreshing=false
    private var lastCatalogScan=0L
    private fun refresh(){
        // A direct refresh supersedes a scheduled package refresh, even if a
        // gesture or in-flight scan will defer its actual work.
        cancelPackageRefresh()
        if(loadFailed||isDestroyed||!callbackRegistered||setupPending)return
        if(tracking||drag!=null||quickFolder!=null||inlineSession.active){refreshAfterGesture=true;return}
        if(refreshing){packageRefreshBatch.deferRefresh();return}
        packageRefreshBatch.consumeDeferredRefresh()
        refreshing=true
        val forced=catalogDirty;catalogDirty=false
        val changes=iconChanges;iconChanges=CatalogIconChanges.NONE
        val scanStart=SystemClock.elapsedRealtime()
        val measureProjection=!ready&&traceStartup
        val epoch=catalogEpoch.capture()
        val frame=if(measureProjection)loadingPass.start(scanStart) else null
        val attempts=if(measureProjection){
            (startupAttempts?:CatalogAttempts(activityCreatedAt).also{startupAttempts=it}).also{it.start(scanStart)}
        }else null
        val includeProfiles=prefs.getBoolean("otherProfiles",false)
        val packId=selectedIconPack()
        val previousPack=iconPack
        val rawOverrides=overrideRaw()
        val previousOverrides=individualIcons
        val reloadPack=packId!=loadedIconPackId||changes.requiresPackReload(packId,previousOverrides.values.mapNotNull{it.pack})
        val previousIndividualPacks=individualPacks
        val trace=catalogRefreshTraceForTest
        val usageEpoch=usageConsent.capture()
        val allowUsage=prefs.getBoolean("systemUsage",false)
        worker.execute {
            val workerStart=SystemClock.elapsedRealtime()
            val cpuStart=if(trace!=null)android.os.Debug.threadCpuTimeNanos()else 0L
            val wallStart=if(trace!=null)SystemClock.elapsedRealtimeNanos()else 0L
            trace?.attempt()
            // The serial worker can have queued document/icon tasks ahead of
            // this refresh. Do not start expensive preparation for an obsolete
            // epoch. Keep cancellation in the same Result/UI completion path.
            val prepared=runCatching{
                catalogEpoch.requireCurrent(epoch)
                val nextPack=if(reloadPack)IconPack.load(this,packId) else previousPack
                catalogEpoch.requireCurrent(epoch)
                val overrides=runCatching{IconOverrideCodec.decode(rawOverrides)}.getOrDefault(emptyMap())
                val packs=if(reloadPack||overrides!=previousOverrides){
                    overrides.values.mapNotNull{it.pack}.distinct().mapNotNull{pkg->
                        catalogEpoch.requireCurrent(epoch)
                        val loadedPack=if(pkg==packId)nextPack else IconPack.load(this,pkg)
                        loadedPack?.let{pkg to it}
                    }.toMap()
                }else previousIndividualPacks
                catalogEpoch.requireCurrent(epoch)
                Triple(nextPack,overrides,packs)
            }
            val packEnd=SystemClock.elapsedRealtime()
            var scanEnd=packEnd
            var scanInvoked=false
            val loadedBeforeFinalProfileCheck=prepared.mapCatching {
                catalogEpoch.requireCurrent(epoch)
                scanInvoked=true
                trace?.scan()
                val scan=profileCatalog.scan(includeProfiles)
                scanEnd=SystemClock.elapsedRealtime()
                catalogEpoch.requireCurrent(epoch)
                trace?.metadataStarted()
                // An unavailable or empty platform scan must not trigger
                // a 124 MB extraction that cannot classify any app.
                val lookupStart=SystemClock.elapsedRealtime()
                val lookup=if(scan.apps.isEmpty())OfflineCategories.BatchResult(emptyMap(),
                    OfflineCategories.LookupStats(0,0,0,false))
                else OfflineCategories.open(this).use{categories->
                    val openedAt=SystemClock.elapsedRealtime()
                    catalogEpoch.requireCurrent(epoch)
                    val batch=categories.findAll(scan.apps.values.asSequence().map{it.first().componentName.packageName}.asIterable()){
                        catalogEpoch.requireCurrent(epoch)
                    }
                    batch.copy(stats=batch.stats.copy(openMs=openedAt-lookupStart,
                        queryMs=SystemClock.elapsedRealtime()-openedAt,extracted=categories.extracted,extraction=categories.extraction))
                }
                catalogEpoch.requireCurrent(epoch)
                val projectionStart=SystemClock.elapsedRealtime()
                val lookupMs=projectionStart-lookupStart
                val labels=CatalogCategoryLabels(resources.configuration.locales[0].language=="ru",::getString)
                val projected=CatalogMetadataProjection.project(scan.apps,lookup.matches,labels,
                    {it.componentName.packageName},{it.label.toString()},{it.applicationInfo.category},
                    {catalogEpoch.requireCurrent(epoch)},measureProjection,
                    cpu=if(measureProjection)CatalogMetadataProjection.CpuClock{android.os.Debug.threadCpuTimeNanos()}else null)
                catalogEpoch.requireCurrent(epoch)
                trace?.metadataCompleted()
                Triple(scan,projected.items,lookup.stats.copy(projectionMs=SystemClock.elapsedRealtime()-projectionStart,
                    projectionDetail=projected.detail) to lookupMs)
            }
            val metadataEnd=SystemClock.elapsedRealtime()
            val usage=if(allowUsage&&loadedBeforeFinalProfileCheck.isSuccess&&catalogEpoch.isCurrent(epoch))runCatching{systemUsage.read(loadedBeforeFinalProfileCheck.getOrNull()?.first?.apps?.keys?.filter{!ProfileIdentity.secondary(it)}?.toSet() ?: emptySet())}.getOrDefault(emptyMap())else emptyMap()
            val loaded=loadedBeforeFinalProfileCheck.mapCatching{(scan,metadata,stats)->
                catalogEpoch.requireCurrent(epoch)
                val validated=profileCatalog.revalidateSecondary(scan)
                catalogEpoch.requireCurrent(epoch)
                Triple(validated,if(validated===scan)metadata else metadata.filter{it.id in validated.apps},stats)
            }
            if(trace!=null){
                val cpuEnd=android.os.Debug.threadCpuTimeNanos()
                val cpuNs=if(cpuStart>=0&&cpuEnd>=cpuStart)cpuEnd-cpuStart else null
                trace.workerCompleted(cpuNs,SystemClock.elapsedRealtimeNanos()-wallStart)
            }
            val processBefore=if(frame!=null)Process.getElapsedCpuTime()else -1L
            val workerEnd=SystemClock.elapsedRealtime()
            runOnUiThread {
                val uiEntered=if(measureProjection)SystemClock.elapsedRealtime()else 0L
                frame?.entered(workerEnd,uiEntered,android.os.Debug.threadCpuTimeNanos(),
                    processBefore,Process.getElapsedCpuTime())
                refreshing=false
                if(isDestroyed||loadFailed||!callbackRegistered){
                    attempts?.discard(CatalogAttempts.Discard.INACTIVE)
                    return@runOnUiThread
                }
                val superseded=loaded.exceptionOrNull() is CatalogScanEpoch.Superseded
                if(superseded){
                    trace?.earlyAborted()
                    if(!scanInvoked)trace?.preScanSkipped()
                }
                if(tracking||drag!=null||quickFolder!=null||inlineSession.active){
                    trace?.discarded()
                    attempts?.discard(CatalogAttempts.Discard.GESTURE)
                    catalogDirty=catalogDirty||forced;iconChanges=iconChanges.merge(changes)
                    refreshAfterGesture=true;return@runOnUiThread
                }
                scanSamples.add(SystemClock.elapsedRealtime()-scanStart)
                // A superseded worker is a normal cancellation, not a platform
                // failure: retain every invalidation and never publish partial data.
                if(superseded||loaded.isSuccess&&(!catalogEpoch.isCurrent(epoch)||
                    includeProfiles!=prefs.getBoolean("otherProfiles",false)||packId!=selectedIconPack()||
                    rawOverrides!=overrideRaw()||catalogDirty)){
                    trace?.discarded()
                    attempts?.discard(CatalogAttempts.Discard.STALE)
                    catalogDirty=true
                    iconChanges=iconChanges.merge(changes)
                    if(packageRefreshBatch.restartAfterStale())refresh()
                    return@runOnUiThread
                }
                loaded.onSuccess { (scanned,metadata,lookup) ->
                    val (nextPack,overrides,packs)=prepared.getOrThrow()
                    lastCategoryLookup=lookup.first
                    categoryLookupSamples.add(lookup.second)
                    if(measureProjection){
                        lookup.first.projectionDetail?.let{detail->
                            android.util.Log.i("DPLauncherPerf","category_label_ms=${detail.labelNs/1000000} category_group_ms=${detail.groupNs/1000000} category_projected_apps=${detail.apps} category_platform_fallback_apps=${detail.platformFallbackApps} category_label_failures=${detail.labelFailures}")
                        }
                        val phases=lookup.first.extraction?.let{
                            " category_copy_ms=${it.copyMs} category_sync_ms=${it.syncMs} category_validate_ms=${it.validateMs} category_publish_ms=${it.publishMs} category_copy_cpu_ms=${it.copyCpuMs} category_read_calls=${it.readCalls}"
                        }.orEmpty()
                        android.util.Log.i("DPLauncherPerf","category_lookup_ms=${lookup.second} category_packages=${lookup.first.packages} category_batch_queries=${lookup.first.batchQueries} category_single_queries=${lookup.first.singleQueries} category_available=${lookup.first.available} category_open_ms=${lookup.first.openMs} category_sql_ms=${lookup.first.queryMs} category_projection_ms=${lookup.first.projectionMs} category_extracted=${lookup.first.extracted}"+phases)
                    }
                    if(reloadPack){iconPack=nextPack;loadedIconPackId=packId}
                    val resetAllIcons=reloadPack||overrides!=individualIcons||changes.full
                    if(resetAllIcons)iconCache.evictAll()
                    else for(id in changes.ids)if(iconCache.remove(id)!=null)iconSelectiveRemovals++
                    if(resetAllIcons||changes.affectsPersonal())pinnedIconCache.evictAll()
                    individualIcons=overrides;individualPacks=packs
                    val reconcileStart=SystemClock.elapsedRealtime()
                    val reconcileCpuStart=if(measureProjection)android.os.Debug.threadCpuTimeNanos()else -1L
                    if(measureProjection){
                        startupCatalogMs=reconcileStart-scanStart
                        startupCatalogDetail=longArrayOf(packEnd-workerStart,scanEnd-packEnd,
                            metadataEnd-scanEnd,workerEnd-metadataEnd,reconcileStart-workerEnd)
                    }
                    val next=ProfileScanPolicy.merge(scanned.apps,catalog,scanned.summary.personal,temporarilyUnavailable)
                    val mergedMetadata=ProfileScanPolicy.metadata(scanned.apps.keys,next.keys,metadata,catalogMetadata)
                    profileSummary=scanned.summary;profileScanCompleted=true
                    val oldVisible=workspace.visibleProfileApps
                    scanScopes=scanned.authoritativeScopes
                    workspace.visibleProfileApps=if(scanned.summary.secondaryEnabled)
                        next.keys.filterTo(linkedSetOf(),ProfileIdentity::secondary) else emptySet()
                    val wasReady=ready
                    val oldUsage=usageSnapshot
                    val changedIcons=ProfileScanPolicy.changedKeys(catalog,next,::primaryCatalogIconSame)
                    catalogDeltaCount+=changedIcons.size
                    // Primary component changes and removals are independent of
                    // package callbacks, including on periodic scans.
                    if(!resetAllIcons){
                        for(id in changedIcons)if(iconCache.remove(id)!=null)iconSelectiveRemovals++
                    }
                    val catalogPresentationChanged=changedIcons.isNotEmpty()
                    catalog=next
                    catalogMetadata=mergedMetadata
                    val currentConsent=prefs.getBoolean("systemUsage",false)&&systemUsage.allowed()
                    usageConsent.publish(usageEpoch,currentConsent,usage)
                    if(!currentConsent||usageSnapshot.isEmpty())usageMergeCache.clear()
                    val before=workspace.snapshot(); val wasInitialized=workspace.initialized
                    recordObserved(ProfileScanPolicy.observedIds(next.keys,before,scanScopes,temporarilyUnavailable))
                    val beforeRemoved=workspace.removedSnapshot()
                    val reconcileBegin=SystemClock.elapsedRealtime()
                    val changed=workspace.reconcile(mergedMetadata,orientation=orientation(),authoritativeScopes=scanScopes,preserveIds=temporarilyUnavailable,autoCategories=prefs.getBoolean("autoCategories",true),rootReservationProvider=::categoryRootReservations,rootCapacityProvider=::batchRootCapacity)
                    reconcileSamples.add(SystemClock.elapsedRealtime()-reconcileBegin)
                    val after=workspace.snapshot()
                    if(changed&&before===after&&wasInitialized&&beforeRemoved===workspace.removedSnapshot())reconcileNoOps++
                    var layoutChanged=changed&&before!==after&&before!=after
                    if(changed && (layoutChanged||!wasInitialized||beforeRemoved!=workspace.removedSnapshot()) && !persist()){
                        workspace.restore(before,wasInitialized);workspace.restoreRemoved(beforeRemoved)
                        layoutChanged=false
                    }
                    if(measureProjection){
                        val reconcileCpuEnd=android.os.Debug.threadCpuTimeNanos()
                        startupReconcileMs=SystemClock.elapsedRealtime()-reconcileStart
                        startupCatalogTiming=CatalogStartupTiming(scanStart,workerStart,workerEnd,uiEntered,
                            reconcileStart,lookup.first.projectionDetail?.labelCpuNs,reconcileCpuStart,reconcileCpuEnd)
                    }
                    ready=true
                    lastCatalogScan=SystemClock.elapsedRealtime()
                    trace?.published()
                    if(workspace.get(currentFolder)==null && currentFolder!=Workspace.ROOT) currentFolder=Workspace.ROOT
                    if(!searching&&!settings&&(!wasReady||forced||catalogPresentationChanged||oldVisible!=workspace.visibleProfileApps||layoutChanged||oldUsage!=usageSnapshot&&dockEnabled()&&dockMode()!=DockMode.MANUAL)){
                        val firstDesktop=!wasReady&&currentFolder==Workspace.ROOT
                        val timing=if(firstDesktop&&traceStartup)DesktopRenderTiming() else null
                        val renderStart=SystemClock.elapsedRealtime()
                        timing?.start()
                        render(preserveGrid=wasReady,timing=timing,firstDesktop=firstDesktop)
                        timing?.finish()
                        if(measureProjection){
                            val renderEnd=SystemClock.elapsedRealtime()
                            startupRenderMs=renderEnd-renderStart
                            if(timing!=null)startupCatalogTiming?.rendered(renderEnd)
                            startupRenderTiming=timing
                        }
                    }
                    else if(searching&&(!wasReady||forced||catalogPresentationChanged||oldVisible!=workspace.visibleProfileApps||layoutChanged||oldUsage!=usageSnapshot||resetAllIcons)){
                        val searchIcons=if(resetAllIcons)CatalogIconChanges.FULL else changes.merge(CatalogIconChanges.forIds(changedIcons))
                        refreshSearchResults(searchIcons)
                    }
                }.onFailure { attempts?.discard(CatalogAttempts.Discard.FAILURE);trace?.discarded();markCatalogDirty();hideSecondaryUntilScan();Toast.makeText(this,R.string.launch_error,Toast.LENGTH_SHORT).show() }
                if(packageRefreshBatch.consumeDeferredRefresh())refresh()
            }
        }
    }
    private fun persist():Boolean=try{store.save(workspace);runCatching{AutoBackup.changed(this)};true}catch(e:Exception){
        Toast.makeText(this,R.string.save_not_durable,Toast.LENGTH_LONG).show();false
    }
    private fun label(e:Entry)=when(e.id){Workspace.NEW->getString(R.string.new_apps);Workspace.ARCHIVE->getString(R.string.archive);else->if(e.kind==Kind.APP&&ProfileIdentity.secondary(e.id))getString(R.string.profile_app_label,e.label)else e.label}
    private var systemVideoWasActive=false
    private fun systemVideoActive()=runCatching{WallpaperManager.getInstance(this).wallpaperInfo?.component?.className==DpVideoWallpaperService::class.java.name}.getOrDefault(false)
    /** Keep the actual TextureView and script renderer attached across navigation.
     * Only the foreground content changes. Settings/search cover the background
     * opaquely and suspend its work without replacing the video source. */
    private fun syncHomeWallpaper(desktop:Boolean){
        if(!::wallpaperLayer.isInitialized)return
        if(!desktop){
            homeVideo?.setHomeVisible(false)
            homeScript?.setHomeVisible(false)
            return
        }
        systemVideoWasActive=systemVideoActive()
        val inside=prefs.getBoolean("dpWallpaperInside",false)
        val video=if(activeSolid()==null&&(inside||systemVideoWasActive))VideoWallpaperStore.selected(this) else null
        val key=HomeWallpaperKey(video,inside,systemVideoWasActive)
        if(wallpaperKey!=key){
            wallpaperLayer.removeAllViews()
            homeVideo=null;homeScript=null;homeVideoTint=null
            wallpaperKey=key
            wallpaperLayer.setBackgroundColor(if(video!=null&&!systemVideoWasActive)Color.BLACK else Color.TRANSPARENT)
            if(video!=null){
                if(!systemVideoWasActive)homeVideo=VideoWallpaperView(this,VideoWallpaperStore.file(this,video)).also{
                    wallpaperLayer.addView(it,FrameLayout.LayoutParams(-1,-1))
                }
                homeVideoTint=View(this).apply{
                    importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
                }.also{wallpaperLayer.addView(it,FrameLayout.LayoutParams(-1,-1))}
            }
            if(inside)homeScript=DpWallpaperView(this,privateHome=true,videoOverlay=video!=null,timing=wallpaperTiming).also{
                wallpaperLayer.addView(it,FrameLayout.LayoutParams(-1,-1))
            }
        }
        homeVideoTint?.setBackgroundColor(DpWallpaperSettings.videoTint(this))
        homeVideo?.setHomeVisible(true)
        homeScript?.setHomeVisible(true)
    }
    private var collectedFolderScrolls:MutableList<FolderScrollUpdate>?=null
    private fun saveFolderScroll(update:FolderScrollUpdate){
        val batch=collectedFolderScrolls
        if(batch!=null)batch.add(update)
        else FolderScrollCommit.apply(workspace,listOf(update),::persist)
    }
    private fun flushFolderPanels(){
        if(folderPanelViews.isEmpty()||collectedFolderScrolls!=null)return
        val batch=ArrayList<FolderScrollUpdate>()
        collectedFolderScrolls=batch
        try{folderPanelViews.values.forEach{it.flushScroll()}}
        finally{collectedFolderScrolls=null}
        if(batch.isNotEmpty())FolderScrollCommit.apply(workspace,batch,::persist)
    }
    // Use the same window and padding for this synchronous layout. Insets and
    // post-layout viewport checks still remeasure after the window changes.
    private fun resetRoot(firstDesktop:Boolean=false):Pair<Int,Int>{
        stopHomeFrameProbe()
        startupCatalogTiming?.rootReplaced()
        cancelWidgetPress();flushFolderPanels();folderPanelViews.clear()
        closeInlineEditor(false)
        overlay?.let{if(::surface.isInitialized)surface.removeView(it)}
        cancelEmbeddedWeb()
        searchCancelWeb=null
        searchRefresh=null
        searchCancelSubmission=null
        searchUndo=null
        searchField=null
        cancelContactSearch()
        val desktop=!searching&&!settings
        renderedDesktopArea=null;viewportCheckPending=null
        if(!desktop)lastRenderedFolder=null
        val first=!::surface.isInitialized
        val hasRoot=!first&&::root.isInitialized
        val eligible=hasRoot&&firstDesktop&&desktop&&currentFolder==Workspace.ROOT&&
            root.isAttachedToWindow&&activityStarted&&updateResumed&&!isFinishing&&!isDestroyed
        // Capture the content size before removing the label requests layout.
        // On older Android versions the decor and HOME may receive different
        // insets. Only this very same, settled container can supply the size.
        val loadingArea=if(eligible&&!surface.isLayoutRequested)measuredWorkspace(root) else null
        val reuse=hasRoot&&loadingPass.consume(surface,root,eligible)
        plannedFromLoading=reuse&&loadingArea!=null
        if(first){
            surface=FrameLayout(this)
            wallpaperLayer=FrameLayout(this).apply{
                importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            }
            surface.addView(wallpaperLayer,FrameLayout.LayoutParams(-1,-1))
        }else if(!reuse&&::root.isInitialized)surface.removeView(root)
        syncHomeWallpaper(desktop)
        val video=if(desktop)wallpaperKey?.video else null
        val metrics=PlatformWindow.current(this)
        val pad=contentPadding(metrics.insets,desktop)
        if(!reuse)root=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
        root.setBackgroundColor(if(desktop)if(activeSolid()!=null||video!=null)Color.TRANSPARENT else backgroundTint() else if(lightUi())0xfff5f7fa.toInt() else 0xff202A34.toInt())
        root.setPadding(pad.left,pad.top,pad.right,pad.bottom)
        if(!reuse)surface.addView(root,FrameLayout.LayoutParams(-1,-1))
        cells.clear();cellEntries=emptyMap();gridScroll=null;widgetScrollGrid=null;recycledGrid=null;settingsBody=null;dockView=null;widgetView=null;inlineWidgetViews.clear();inlineWidgetHosts.clear()
        if(first)setContentView(surface)
        val lightBackground=!desktop&&lightUi()
        if(lightBars!=lightBackground){
            PlatformWindow.barContrast(this,lightBackground)
            lightBars=lightBackground
        }
        val currentRoot=root
        fun applyStatusBar(){
            if(root!==currentRoot||isDestroyed||!currentRoot.isAttachedToWindow)return
            PlatformWindow.statusBar(this,currentRoot,desktop&&hideStatus())
            if(updateResumed&&homeNavigationBarDelegate.isInitialized())homeNavigationBar.sync()
        }
        // PhoneWindow's controller may dereference a nonexistent DecorView during onCreate.
        // Resolve through the attached view instead; ignore callbacks from replaced roots.
        if(currentRoot.isAttachedToWindow)applyStatusBar()
        else currentRoot.addOnAttachStateChangeListener(object:View.OnAttachStateChangeListener{
            override fun onViewAttachedToWindow(v:View){
                v.removeOnAttachStateChangeListener(this)
                v.post{applyStatusBar()}
            }
            override fun onViewDetachedFromWindow(v:View){v.removeOnAttachStateChangeListener(this)}
        })
        // The reused desktop already owns the live insets and layout listeners.
        // Padding, wallpaper and status-bar policy were refreshed above.
        if(reuse){
            root.requestApplyInsets()
            // Never cache a provisional value. scheduleViewportCheck still
            // reconciles the final layout, including changes to bars or IME.
            return loadingArea ?: paddedArea(metrics,pad)
        }
        root.setOnApplyWindowInsetsListener { v,insets ->
            val pad=contentPadding(insets,desktop)
            if(v.paddingLeft!=pad.left||v.paddingTop!=pad.top||v.paddingRight!=pad.right||v.paddingBottom!=pad.bottom)
                v.setPadding(pad.left,pad.top,pad.right,pad.bottom)
            if(desktop)scheduleViewportCheck(currentRoot)
            insets
        }
        if(desktop)currentRoot.addOnLayoutChangeListener{_,_,_,_,_,_,_,_,_->scheduleViewportCheck(currentRoot)}
        root.requestApplyInsets()
        return paddedArea(metrics,pad)
    }
    private fun appDrawable(id:String):Drawable? {
        iconCache.get(id)?.let{return it.newDrawable(resources).mutate()}
        val d=runCatching{catalog[id]?.firstOrNull()?.let{
            if(ProfileIdentity.secondary(id))it.getBadgedIcon(0)
            else{
                val custom=individualIcons[id]
                if(custom==null)iconPack?.drawable(it.componentName) ?: it.getIcon(0)
                else if(custom.pack==null)it.getIcon(0)
                else individualPacks[custom.pack]?.drawable(requireNotNull(custom.drawable)) ?: it.getIcon(0)
            }
        }}.getOrNull() ?: return null
        d.constantState?.let{iconCache.put(id,it)}
        return d.mutate()
    }
    private fun lightUi()=prefs.getString("uiTheme","DARK")=="LIGHT"
    private fun uiTextColor()=if(searching||settings){if(lightUi())0xff18232d.toInt() else Color.WHITE} else if(activeSolid()?.let(SolidWallpaper::darkText)==true)Color.BLACK else Color.WHITE
    private fun iconDescription(e:Entry):String{
        val normal=if(e.kind==Kind.FOLDER)getString(R.string.folder_accessibility,label(e))else label(e)
        return if(workspace.highlightsNew(e.id))getString(R.string.unopened_accessibility,normal)else normal
    }
    private inner class BadgeIcon(var entry:Entry):ImageView(this@HomeActivity){
        private val paint=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(canvas:android.graphics.Canvas){
            (drawable as? FolderIconDrawable)?.let { folder ->
                folder.targetPixels=if(canvas.isHardwareAccelerated && scaleType==ImageView.ScaleType.FIT_CENTER)
                    minOf(width-paddingLeft-paddingRight,height-paddingTop-paddingBottom) else 0
            }
            super.onDraw(canvas)
            if(workspace.highlightsNew(entry.id)){
                paint.color=0xff35c8e8.toInt();paint.style=android.graphics.Paint.Style.STROKE;paint.strokeWidth=dp(2).toFloat()
                val inset=dp(2).toFloat()
                canvas.drawRoundRect(inset,inset,width-inset,height-inset,dp(9).toFloat(),dp(9).toFloat(),paint)
                paint.style=android.graphics.Paint.Style.FILL
                canvas.drawCircle(dp(7).toFloat(),dp(7).toFloat(),dp(4).toFloat(),paint)
            }
            if(entry.kind!=Kind.APP)return
            val badge=DockPolicy.badge(NotificationBadges.count(entry.id),badgeMode()) ?: return
            val cx=(width-paddingRight-dp(2)).toFloat().coerceAtLeast(dp(9).toFloat())
            val cy=(paddingTop+dp(3)).toFloat().coerceAtLeast(dp(8).toFloat())
            paint.color=0xffd84343.toInt()
            if(badge.isEmpty())canvas.drawCircle(cx,cy,dp(4).toFloat(),paint)
            else{
                paint.textSize=dp(10).toFloat();paint.typeface=android.graphics.Typeface.DEFAULT_BOLD
                val half=maxOf(dp(8).toFloat(),paint.measureText(badge)/2+dp(3))
                canvas.drawRoundRect(cx-half,cy-dp(8),cx+half,cy+dp(8),dp(8).toFloat(),dp(8).toFloat(),paint)
                paint.color=Color.WHITE;paint.textAlign=android.graphics.Paint.Align.CENTER
                canvas.drawText(badge,cx,cy-(paint.ascent()+paint.descent())/2,paint)
            }
        }
    }
    private fun iconPadding(cell:Int)=dp(maxOf(2,(cell-iconDp())/2))
    private fun icon(e:Entry,reused:BadgeIcon?=null,cell:Int=cellDp(),accessible:Boolean=true)=
        bindBadgeIcon(e,reused,iconPadding(cell),accessible)
    private fun bindBadgeIcon(e:Entry,reused:BadgeIcon?,pad:Int,accessible:Boolean)=(reused ?: BadgeIcon(e)).apply {
        val changedEntry=entry!=e
        entry=e
        if(background!=null)background=null
        if(alpha!=1f)alpha=1f
        val description=iconDescription(e)
        if(!android.text.TextUtils.equals(contentDescription,description))contentDescription=description
        val importance=if(accessible)View.IMPORTANT_FOR_ACCESSIBILITY_YES else View.IMPORTANT_FOR_ACCESSIBILITY_NO
        if(importantForAccessibility!=importance)importantForAccessibility=importance
        if(scaleType!=ImageView.ScaleType.FIT_CENTER)scaleType=ImageView.ScaleType.FIT_CENTER
        if(e.kind==Kind.APP)setImageDrawable(appDrawable(e.id))
        else if(e.kind==Kind.WEB)setImageResource(android.R.drawable.ic_menu_compass)
        else if(e.kind==Kind.PINNED)setImageDrawable(pinnedDrawable(e) ?: getDrawable(android.R.drawable.ic_menu_compass))
        else{
            setImageDrawable(FolderIconDrawable.make(this@HomeActivity,e,e.folderIcon?.let(::appDrawable),folderArtwork))
        }
        if(paddingLeft!=pad||paddingTop!=pad||paddingRight!=pad||paddingBottom!=pad)setPadding(pad,pad,pad,pad)
        if(changedEntry)invalidate()
    }
    private fun text(s:String)=TextView(this).apply{ text=s;setTextColor(uiTextColor());textSize=16f;gravity=Gravity.CENTER_VERTICAL;setPadding(dp(8),dp(6),dp(8),dp(6)) }
    private fun virtualGrid(items:List<Entry>, cols:Int):GridLayout=GridLayout(this).apply{
        columnCount=cols
        items.forEachIndexed{i,e->
            addView(icon(e).apply{setOnClickListener{open(e)}},
                GridLayout.LayoutParams(GridLayout.spec(i/cols),GridLayout.spec(i%cols,1f)).apply{width=0;height=dp(cellDp())})
        }
    }
    private var normalFolderOverride:String?=null
    private fun folderDefaults()=FolderAccess(prefs.getBoolean("flatFolder",false),prefs.getBoolean("quickEnabled",true),prefs.getBoolean("quickRow",false))
    private fun folderAccess(id:String)=FolderAccess.resolve(workspace.get(id)?.folderModes,folderDefaults())
    private data class GridAnchor(val folder:String,val orientation:Orientation,val slot:Int,val entryId:String?,val end:Boolean)
    private fun captureGridAnchor():GridAnchor?{
        val grid=recycledGrid ?: return null
        if(searching||settings||cellParent!=currentFolder||grid.childCount==0||grid.count==0)return null
        val slot=grid.firstVisiblePosition
        val lastEntry=cellEntries.keys.maxOrNull() ?: return null
        // Only pin the tail if the final actual entry is visible; padding cells
        // alone are not a meaningful anchor.
        val end=lastEntry in slot..grid.lastVisiblePosition
        val anchor=if(end)lastEntry else slot
        return GridAnchor(currentFolder,orientation(),anchor,cellEntries[anchor]?.id,end)
    }
    private fun restoreGridAnchor(grid:GridView,anchor:GridAnchor?){
        if(anchor==null||anchor.folder!=currentFolder||anchor.orientation!=orientation()||grid.count<=0)return
        val slot=anchor.entryId?.let{id->cellEntries.entries.firstOrNull{it.value.id==id}?.key}
            ?: anchor.slot.coerceIn(0,grid.count-1)
        if(slot !in 0 until grid.count)return
        // Apply before first layout and again on the first laid-out frame if
        // focus/IME restoration displaced the requested position.
        grid.setSelection(slot)
        val observer=grid.viewTreeObserver
        observer.addOnPreDrawListener(object:ViewTreeObserver.OnPreDrawListener{
            override fun onPreDraw():Boolean{
                val live=grid.viewTreeObserver
                if(live.isAlive)live.removeOnPreDrawListener(this)
                if(recycledGrid!==grid||currentFolder!=anchor.folder||orientation()!=anchor.orientation)return true
                if(anchor.end){
                    if(slot !in grid.firstVisiblePosition..grid.lastVisiblePosition)grid.setSelection(slot)
                }else if(slot !in grid.firstVisiblePosition..grid.lastVisiblePosition){
                    grid.setSelection(slot)
                }
                return true
            }
        })
    }
    private fun folderPanelView(entry:Entry):FolderPanelView{
        val o=orientation()
        val state=requireNotNull(entry.panel(o))
        val view=FolderPanelView(this,entry.id,label(entry),workspace.children(entry.id,o),state,::label,
            {child,recycled->icon(child,recycled as? BadgeIcon,42)},workspace::highlightsNew,::open,
            {workspace.get(entry.id)?.let(::open)},{if(!workspace.locked&&!startInlineFolderEdit(entry.id))folderPanelSizeDialog(entry.id)},
            {id,index,offset->
                saveFolderScroll(FolderScrollUpdate(entry.id,o,id,index,offset))
            })
        folderPanelViews[entry.id]=view
        inlineWidgetViews.add(view)
        return view
    }
    private fun render(preserveGrid:Boolean=false,timing:DesktopRenderTiming?=null,firstDesktop:Boolean=false){
        val renderStart=SystemClock.elapsedRealtime()
        val gridAnchor=if(preserveGrid)captureGridAnchor()else null
        val scrollOffset=if(preserveGrid&&currentFolder==Workspace.ROOT)widgetScrollGrid?.scrollY else null
        searching=false;settings=false
        val estimate=resetRoot(firstDesktop=firstDesktop)
        timing?.rootReady()
        // The first loading frame does not contain a grid or a widget host.
        // Do not query providers or calculate workspace geometry just to discard it.
        if(!ready&&catalog.isEmpty()){
            val placeholder=text(getString(R.string.loading))
            root.addView(placeholder)
            loadingPass.watch(surface,root,placeholder)
            return
        }
        val cellSize=cellDp()
        val (areaWidth,areaHeight)=workspaceArea(cellSize,estimate)
        // Folders have no desktop widget shelf/grid: skip provider lookups and root planning.
        val atRoot=currentFolder==Workspace.ROOT
        if(atRoot)renderedDesktopArea=areaWidth to areaHeight
        val planner=if(atRoot)widgetPlanner(cellSize) else null
        val widgetLayout=if(planner!=null){
            // One binding snapshot supplies both the layout and the comparison baseline.
            val bindings=widgetShelf.bindings()
            renderedWidgets=if(bindings.isEmpty())emptyMap() else widgetShelf.presentation(bindings)
            val tiles=if(bindings.isEmpty())emptyList() else bindings.mapNotNull{binding->
                binding.info?.let{widgetTile(binding.record,it,cellSize)}
            }
            planner.desktop(areaWidth,areaHeight,tiles)
        }else WidgetDesktopLayout(emptyList(),emptyList(),WorkspaceGeometry.measure(areaWidth,areaHeight,dp(cellSize)))
        val panels=planner?.panelPlan(widgetLayout)?.expanded ?: emptyList()
        val widgetRowsForRender=widgetLayout.shelf
        val metrics=widgetLayout.metrics
        val cols=metrics.columns
        val physicalCapacity=metrics.capacity
        if(atRoot)rootCapacity=if(fixedRequested()&&workspace.fitsRoot(orientation(),physicalCapacity))physicalCapacity else Int.MAX_VALUE
        val folderContent=if(atRoot)root else{
            val position=FolderOpenPosition.fromStored(prefs.getString("folderOpenPosition",null))
            val access=folderAccess(currentFolder)
            val minimum=dp(48+cellSize+if(access.flat||access.row)maxOf(48,cellSize)else 0)
            OpenFolderPresentation.attach(root,position.fitting(estimate.second,minimum),
                workspace.get(currentFolder)?.openStyle ?: FolderOpenStyle.DEFAULT,uiTextColor(),::emptyMenu)
        }
        if(currentFolder!=Workspace.ROOT) folderContent.addView(text(workspace.get(currentFolder)?.let(::label)?: "").apply{
            setOnLongClickListener{emptyMenu();true}
            if(Build.VERSION.SDK_INT>=28)isAccessibilityHeading=true;minHeight=dp(48);contentDescription=getString(R.string.folder_back,text.toString())
            setOnClickListener{currentFolder=workspace.get(currentFolder)?.parent?:Workspace.ROOT;render()}
        })
         if(currentFolder==Workspace.ROOT){
            val rows=widgetRowsForRender
            if(rows.isNotEmpty()){
                val shelf=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
                for(row in rows){
                    val line=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
                    for(cell in row.cells){
                        val view=widgetShelf.view(cell.id) ?: text(getString(R.string.widget_unavailable))
                        line.addView(view,LinearLayout.LayoutParams(0,-1,cell.span.toFloat()))
                    }
                    val remaining=2-row.cells.sumOf{it.span}
                    if(remaining>0)line.addView(Space(this),LinearLayout.LayoutParams(0,-1,remaining.toFloat()))
                    shelf.addView(line,LinearLayout.LayoutParams(-1,row.height))
                }
                widgetView=shelf
                root.addView(shelf,LinearLayout.LayoutParams(-1,rows.sumOf{it.height}))
            }
        }
        if(currentFolder==Workspace.ROOT&&fixedRequested()&&rootCapacity==Int.MAX_VALUE)
            root.addView(text(getString(R.string.fixed_overflow)).apply{textSize=12f})
        if(currentFolder!=Workspace.ROOT&&folderAccess(currentFolder).flat&&normalFolderOverride!=currentFolder){
            val rows=workspace.folderRows(currentFolder,orientation(),cols)
            val list=ListView(this).apply{
                divider=null;dividerHeight=0;setSelector(android.R.color.transparent)
                adapter=object:BaseAdapter(){
                    override fun getCount()=rows.size
                    override fun getItem(position:Int)=rows[position]
                    override fun getItemId(position:Int)=position.toLong()
                    override fun getViewTypeCount()=2
                    override fun getItemViewType(position:Int)=if(rows[position] is FolderRow.Header)0 else 1
                    override fun isEnabled(position:Int)=false
                    override fun areAllItemsEnabled()=false
                    override fun getView(position:Int,convertView:View?,parent:ViewGroup):View{
                        return when(val row=rows[position]){
                            is FolderRow.Header->(convertView as? TextView ?: text("")).apply{
                                text=label(row.folder);setTextColor(uiTextColor())
                                importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_YES
                                if(Build.VERSION.SDK_INT>=28)isAccessibilityHeading=true
                            }
                            is FolderRow.Icons->{
                                val container=convertView as? LinearLayout ?: LinearLayout(this@HomeActivity).apply{
                                    orientation=LinearLayout.HORIZONTAL
                                    for(i in 0 until cols)addView(FrameLayout(this@HomeActivity),LinearLayout.LayoutParams(0,dp(cellDp()),1f))
                                }
                                for(i in 0 until cols){
                                    val frame=container.getChildAt(i) as FrameLayout
                                    val entry=row.entries.getOrNull(i)
                                    if(entry==null){frame.removeAllViews();frame.setOnLongClickListener{emptyMenu();true};continue}
                                    frame.setOnLongClickListener(null);frame.isLongClickable=false
                                    val old=frame.getChildAt(0) as? BadgeIcon
                                    val v=icon(entry,old).apply{setOnClickListener{open(entry)}}
                                    if(old==null){frame.removeAllViews();frame.addView(v,FrameLayout.LayoutParams(-1,-1))}
                                }
                                container
                            }
                        }
                    }
                }
            }
            list.setOnLongClickListener{emptyMenu();true}
            folderContent.addView(list,LinearLayout.LayoutParams(-1,0,1f))
            folderContent.addView(Button(this).apply{text=getString(R.string.normal_folder);setOnClickListener{normalFolderOverride=currentFolder;render()}})
            recordGridPreparation(renderStart)
            return
        }
        if(currentFolder!=Workspace.ROOT&&folderAccess(currentFolder).row){
            val ranked=UsageRanking.rank(workspace.folderApps(currentFolder,orientation(),true),stats(),true,cols)
            if(ranked.isNotEmpty())folderContent.addView(virtualGrid(ranked,cols))
        }
        timing?.layoutReady()
        cellParent=currentFolder
        val o=orientation()
        val items=workspace.children(currentFolder,o)
        val panelIds:Set<String> = if(panels.isEmpty())emptySet() else panels.mapTo(hashSetOf()){it.id}
        val bySlot=LinkedHashMap<Int,Entry>()
        var last=0
        for(item in items){
            val slot=item.slot(o)
            last=maxOf(last,slot+1)
            if(item.id !in panelIds)bySlot[slot]=item
        }
        cellEntries=bySlot
        val desktop=currentFolder==Workspace.ROOT
        val fixed=desktop&&rootCapacity!=Int.MAX_VALUE
        val count=if(desktop)metrics.count(last,fixed) else GridSlots.count(cols,2,last)
        val hasSpans=desktop&&(widgetLayout.grid.isNotEmpty()||panels.isNotEmpty())
        timing?.slotsReady(if(fixed)"fixed" else if(hasSpans)"spans" else "grid")
        if(fixed){
            val grid=GridLayout(this).apply{columnCount=cols}
            val anchors=widgetLayout.grid.associateBy{it.anchor}
            val panelAnchors=panels.associateBy{it.rectangle.anchor}
            val covered=(widgetLayout.grid.flatMap{it.slots(cols)}+panels.flatMap{it.rectangle.slots(cols)}).toSet()
            for(i in 0 until count){
                val panel=panelAnchors[i]
                if(panel!=null){
                    val rect=panel.rectangle
                    val child=folderPanelView(requireNotNull(workspace.get(panel.id)))
                    val lp=GridLayout.LayoutParams(GridLayout.spec(i/cols,rect.rows),
                        GridLayout.spec(i%cols,rect.columns,rect.columns.toFloat())).apply{
                        width=0;height=(0 until rect.rows).sumOf{metrics.heightAt(i+it*cols)}
                        setGravity(Gravity.FILL)
                    }
                    grid.addView(child,lp);continue
                }
                val widget=anchors[i]
                if(widget!=null){
                    val child=widgetShelf.view(widget.id) ?: text(getString(R.string.widget_unavailable))
                    val lp=GridLayout.LayoutParams(GridLayout.spec(i/cols,widget.rows),
                        GridLayout.spec(i%cols,widget.columns,widget.columns.toFloat())).apply{
                        width=0;height=(0 until widget.rows).sumOf{metrics.heightAt(i+it*cols)}
                        setGravity(Gravity.FILL)
                    }
                    grid.addView(child,lp)
                    inlineWidgetViews.add(child)
                    inlineWidgetHosts[widget.id]=child
                    continue
                }
                if(i in covered)continue
                val e=bySlot[i];val child=if(e==null) View(this) else icon(e)
                val lp=GridLayout.LayoutParams(GridLayout.spec(i/cols),GridLayout.spec(i%cols,1f)).apply{width=0;height=metrics.heightAt(i)}
                grid.addView(child,lp);cells[i]=child
                if(e!=null)child.setOnClickListener{open(e)}else child.setOnLongClickListener{emptyMenu();true}
            }
            grid.setOnLongClickListener{emptyMenu();true}
            root.addView(grid,LinearLayout.LayoutParams(-1,0,1f))
        }else if(hasSpans){
            val lastWidget=(widgetLayout.grid.flatMap{it.slots(cols)}+panels.flatMap{it.rectangle.slots(cols)}).maxOrNull()?.plus(1) ?: 0
            val rows=WidgetScrollWindow.rows(cols,metrics.rows,maxOf(last,lastWidget))
            val widgets=widgetLayout.grid.map{rect->
                val child=widgetShelf.view(rect.id) ?: text(getString(R.string.widget_unavailable))
                inlineWidgetViews.add(child)
                inlineWidgetHosts[rect.id]=child
                rect to child
            }+panels.mapIndexed{index,panel->
                val rect=panel.rectangle
                WidgetGridCell(-2-index,rect.anchor,rect.columns,rect.rows) to folderPanelView(requireNotNull(workspace.get(panel.id)))
            }
            val grid=WidgetScrollGrid(this,cols,rows,metrics.rowHeight,widgets,
                cellType={slot->if(bySlot[slot]==null)0 else 1},
                makeCell={slot,recycled->
                    val entry=bySlot[slot]
                    if(recycled==null)createdCells++ else reusedCells++
                    if(entry==null)(recycled ?: View(this)).apply{
                        background=null;contentDescription=getString(R.string.empty_cell)
                        setOnLongClickListener{emptyMenu();true}
                    }else icon(entry,recycled as? BadgeIcon).apply{setOnClickListener{open(entry)}}
                },beforeRecycle={clearHighlight()})
            widgetScrollGrid=grid
            gridScroll=grid
            root.addView(grid,LinearLayout.LayoutParams(-1,0,1f))
            scrollOffset?.let{offset->grid.post{if(widgetScrollGrid===grid)grid.scrollTo(0,offset)}}
        }else{
            val grid=newWorkspaceGrid(this)
            timing?.gridCreated()
            grid.apply{
                numColumns=cols;stretchMode=GridView.STRETCH_COLUMN_WIDTH
                horizontalSpacing=0;verticalSpacing=0
                // The outer root already owns system and edge padding.
                if(desktop)setPadding(0,0,0,0)
                clipToPadding=true
                timing?.gridConfigured()
                val pad=iconPadding(cellSize)
                adapter=object:WorkspaceGridAdapter(bySlot,count,metrics,desktop,getString(R.string.empty_cell)){
                    override fun bindIcon(entry:Entry,recycled:View?)=
                        bindBadgeIcon(entry,recycled as? BadgeIcon,pad,true)
                    override fun recordReuse(reused:Boolean){
                        if(reused)reusedCells++ else createdCells++
                    }
                }
                onItemClickListener=AdapterView.OnItemClickListener{_,_,slot,_->bySlot[slot]?.let(::open)}
                onItemLongClickListener=AdapterView.OnItemLongClickListener{_,_,slot,_->
                    if(bySlot[slot]==null){emptyMenu();true}else false
                }
            }
            if(!desktop)grid.setOnLongClickListener{emptyMenu();true}
            timing?.gridBound()
            recycledGrid=grid
            folderContent.addView(grid,LinearLayout.LayoutParams(-1,0,1f))
            restoreGridAnchor(grid,gridAnchor)
        }
        timing?.gridReady()
        if(desktop&&dockEnabled()){
            val dock=LinearLayout(this).apply{
                orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER
                setBackground(rounded(0x88313D48.toInt()));setPadding(dp(4),dp(4),dp(4),dp(4))
            }
            val mode=dockMode()
            val entries=DockPolicy.entries(workspace,mode,
                if(mode==DockMode.MANUAL)dockIds() else emptyList(),
                if(mode==DockMode.MANUAL)emptyMap() else stats(),cols)
            for(e in entries)dock.addView(icon(e).apply{setOnClickListener{open(e)}},
                LinearLayout.LayoutParams(0,dp(cellDp()),1f))
            if(entries.isEmpty())dock.addView(text(getString(R.string.dock_empty)).apply{gravity=Gravity.CENTER;textSize=12f;setTextColor(Color.WHITE)},LinearLayout.LayoutParams(-1,-1))
            dockView=dock
            root.addView(dock,LinearLayout.LayoutParams(-1,dockHeight()))
        }
        recordGridPreparation(renderStart)
        if(desktop){scheduleViewportCheck(root);markReadyFrame()}
    }
    private fun recordGridPreparation(start:Long){
        val ms=SystemClock.elapsedRealtime()-start
        renderSamples.add(ms)
        val folder=currentFolder
        if(folder!=Workspace.ROOT&&folder!=lastRenderedFolder){
            val first=seenFolders.add(folder)
            if(first&&seenFolders.size>256)seenFolders.remove(seenFolders.first())
            (if(first)firstFolderSamples else repeatFolderSamples).add(ms)
            android.util.Log.d("DPLauncherPerf","folder_prepare_ms=$ms first_since_tracking=$first")
        }
        lastRenderedFolder=folder
    }
    private fun markReadyFrame(){
        if(firstReadyMs!=null||!ready)return
        val frameRoot=root
        val observer=frameRoot.viewTreeObserver
        if(traceStartup&&observer.isAlive){
            stopHomeFrameProbe()
            homeFrameProbe=HomeFrameProbe(window,frameRoot,handler,activityCreatedAt,folders=folderArtwork){
                frameRoot===root&&ready&&!isDestroyed&&!isFinishing&&updateResumed&&
                    !searching&&!settings&&currentFolder==Workspace.ROOT
            }
        }
        observer.addOnPreDrawListener(object:ViewTreeObserver.OnPreDrawListener{
            override fun onPreDraw():Boolean{
                val current=frameRoot.viewTreeObserver
                if(current.isAlive)current.removeOnPreDrawListener(this)
                if(frameRoot===root&&ready&&!searching&&!settings&&currentFolder==Workspace.ROOT&&firstReadyMs==null){
                    val preNs=if(traceStartup)System.nanoTime() else 0L
                    val readyAt=SystemClock.elapsedRealtime()
                    firstReadyMs=readyAt-activityCreatedAt
                    if(!traceStartup){
                        // Signed upgrade QA requires one fresh HOME marker without debug tracing.
                        android.util.Log.i("DPLauncherPerf","ready_pre_draw_ms=$firstReadyMs")
                        reportFullyDrawn()
                        return true
                    }
                    homeFrameProbe?.ready(readyAt-activityCreatedAt,preNs)
                    val planned=renderedDesktopArea
                    val measured=measuredWorkspace(frameRoot)
                    if(planned!=null&&measured!=null){
                        android.util.Log.i("DPLauncherPerf","home_area_v1 ready_ms=$firstReadyMs "+
                            "loading=${if(plannedFromLoading)1 else 0} planned=${planned.first}x${planned.second} "+
                            "actual=${measured.first}x${measured.second-dockHeight()}")
                    }
                    startupAttempts?.record(readyAt-activityCreatedAt)?.let{android.util.Log.i("DPLauncherPerf",it)}
                    startupAttempts=null
                    loadingPass.frame?.record()?.let{android.util.Log.i("DPLauncherPerf",it)}
                    startupCatalogTiming?.record(readyAt)?.let{android.util.Log.i("DPLauncherPerf",it)}
                    startupCatalogTiming=null
                    startupRenderTiming?.let{timing->
                        timing.gridRecord()?.let{android.util.Log.i("DPLauncherPerf",it)}
                        android.util.Log.i("DPLauncherPerf",timing.record())
                    }
                    startupRenderTiming=null
                    android.util.Log.i("DPLauncherPerf","startup_storage_ms=$startupStorageMs startup_initial_ui_ms=$startupInitialUiMs startup_catalog_ms=$startupCatalogMs startup_reconcile_ms=$startupReconcileMs startup_render_ms=$startupRenderMs ready_pre_draw_ms=$firstReadyMs")
                    android.util.Log.i("DPLauncherPerf","catalog_pack_ms=${startupCatalogDetail[0]} catalog_scan_ms=${startupCatalogDetail[1]} catalog_metadata_ms=${startupCatalogDetail[2]} catalog_usage_ms=${startupCatalogDetail[3]} catalog_ui_queue_ms=${startupCatalogDetail[4]}")
                    android.util.Log.i("DPLauncherPerf","startup_update_history_ms=$startupUpdateHistoryMs startup_pin_ms=$startupPinMs startup_backup_schedule_ms=$startupBackupScheduleMs startup_first_resume_ms=${startupResumeMs ?: -1L}")
                    reportFullyDrawn()
                }
                return true
            }
        })
    }
    private fun pinnedDrawable(e:Entry):Drawable?=runCatching{
        if(!launcher.hasShortcutHostPermission()){pinnedIconCache.evictAll();return null}
        pinnedIconCache.get(e.id)?.let{return it.newDrawable(resources).mutate()}
        val query=LauncherApps.ShortcutQuery().setPackage(e.publisher).setShortcutIds(listOf(e.payload ?: return null))
            .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
        val info=launcher.getShortcuts(query,Process.myUserHandle())?.firstOrNull() ?: return null
        val drawable=launcher.getShortcutIconDrawable(info,0) ?: return null
        drawable.constantState?.let{pinnedIconCache.put(e.id,it)}
        drawable.mutate()
    }.getOrNull()
    private fun receivePin(intent:Intent){
        if(intent.action!=LauncherApps.ACTION_CONFIRM_PIN_SHORTCUT)return
        val request=runCatching{launcher.getPinItemRequest(intent)}.getOrNull() ?: return
        if(request.requestType!=LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT||!request.isValid||workspace.locked)return
        val info=request.shortcutInfo ?: return
        if(info.userHandle!=Process.myUserHandle())return
        val id=WebLink.pinnedId(info.`package`,info.id)
        AlertDialog.Builder(this).setTitle(R.string.add_pinned).setMessage(info.shortLabel?.toString() ?: info.id)
            .setPositiveButton(android.R.string.ok){_,_->
                if(workspace.locked||!request.isValid)return@setPositiveButton
                val existed=workspace.get(id)!=null
                if(mutate{workspace.addPinned(info.`package`,info.id,info.shortLabel?.toString() ?: info.id)}){
                    val accepted=runCatching{request.accept()}.getOrDefault(false)
                    pinnedIconCache.remove(id)
                    if(!accepted&&!existed)mutate{workspace.deleteShortcut(id)}
                    if(!accepted)Toast.makeText(this,R.string.launch_error,Toast.LENGTH_SHORT).show()
                    render()
                }
            }.setNegativeButton(android.R.string.cancel,null).show()
    }
    private fun webDialog(){
        if(workspace.locked)return
        val box=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(16),dp(8),dp(16),0)}
        val name=EditText(this).apply{hint=getString(R.string.folder_name);isSingleLine=true}
        val url=EditText(this).apply{hint="https://";inputType=android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI;isSingleLine=true}
        box.addView(name);box.addView(url)
        val d=AlertDialog.Builder(this).setTitle(R.string.add_web).setView(box).setPositiveButton(android.R.string.ok,null).setNegativeButton(android.R.string.cancel,null).create()
        d.setOnShowListener{d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{
            if(mutate{workspace.createWeb(name.text.toString(),url.text.toString(),Workspace.NEW)}){
                d.dismiss();Toast.makeText(this,R.string.web_added,Toast.LENGTH_SHORT).show()
            }else url.error=getString(R.string.invalid_web)
        }}
        d.show()
    }
    private fun open(e:Entry){
        if(e.kind==Kind.FOLDER){
            if(searching)(getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(root.windowToken,0)
            normalFolderOverride=null;currentFolder=e.id;render();return
        }
        if(e.kind==Kind.WEB||e.kind==Kind.PINNED){
            try{
                (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(root.windowToken,0)
                startedExternal=true
                if(e.kind==Kind.WEB){
                    val url=WebLink.normalize(e.payload ?: "") ?: error("Invalid URL")
                    startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE))
                }else launcher.startShortcut(e.publisher ?: error("Missing publisher"),e.payload ?: error("Missing shortcut"),null,null,Process.myUserHandle())
                recordLaunch(e.id)
            }catch(ex:Exception){startedExternal=false;Toast.makeText(this,R.string.launch_error,Toast.LENGTH_SHORT).show()}
            return
        }
        val secondary=ProfileIdentity.secondary(e.id)
        val optedIn=prefs.getBoolean("otherProfiles",false)
        val visible=workspace.visible(e)
        val info=if(ProfileScanPolicy.mayLaunch(secondary,optedIn,visible,true))catalog[e.id]?.firstOrNull{profileCatalog.launchable(it,e.id)} else null
        if(info==null){
            if(secondary)hideSecondaryUntilScan()
            markCatalogDirty();refresh();documentMessage(R.string.profile_unavailable);return
        }
        start(info,e.id)
    }
    private fun start(info:LauncherActivityInfo,id:String,floating:Boolean=false,adjustWindow:Boolean=false){
        val entry=workspace.get(id)
        if(entry==null||!ProfileScanPolicy.mayLaunch(ProfileIdentity.secondary(id),prefs.getBoolean("otherProfiles",false),workspace.visible(entry),profileCatalog.launchable(info,id))){
            if(ProfileIdentity.secondary(id))hideSecondaryUntilScan()
            markCatalogDirty();refresh();documentMessage(R.string.profile_unavailable);return
        }
        try{
            (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(root.windowToken,0)
            val options=if(floating)NavigationWindowActions.launchOptions(this) ?: error("No launch bounds") else null
            startedExternal=true;launcher.startMainActivity(info.componentName,info.user,null,options)
            if(adjustWindow && !NavigationGestureService.adjustLaunchedShortcut(info.componentName,info.applicationInfo.uid))
                Toast.makeText(this,R.string.nav_float_unverified,Toast.LENGTH_LONG).show()
            recordLaunch(id)
            if(workspace.get(id)?.unopened==true){mutate{workspace.markOpened(id)};if(::surface.isInitialized)invalidateIcons(surface)}
        }catch(e:Exception){startedExternal=false;if(ProfileIdentity.secondary(id))hideSecondaryUntilScan();markCatalogDirty();refresh();Toast.makeText(this,R.string.launch_error,Toast.LENGTH_SHORT).show()}
    }
    private fun localStats()=usageStore.localStats()
    private fun recordLaunch(id:String)=usageStore.recordLaunch(id)
    private fun invalidateSystemUsage(){
        usageConsent.invalidate()
        usageMergeCache.clear()
    }
    private fun stats():Map<String,LaunchStat>{
        val local=localStats()
        if(usageSnapshot.isEmpty()){usageMergeCache.clear();return local}
        if(!prefs.getBoolean("systemUsage",false)||!systemUsage.allowed()){
            invalidateSystemUsage();return local
        }
        return usageMergeCache.get(local,usageSnapshot)
    }
    private fun observed()=usageStore.observed()
    private fun recordObserved(ids:Set<String>)=usageStore.recordObserved(ids)
    private fun aliases(raw:String=prefs.getString("aliases","{}").orEmpty())=searchStore.aliases(raw)
    private fun editAliases(e:Entry){
        searchDialogs.aliases(aliases()[e.id].orEmpty()){values->
            val map=aliases().toMutableMap()
            if(values.isEmpty())map.remove(e.id)else map[e.id]=values
            searchStore.saveAliases(map)
            refreshSearchResults()
        }
    }
    private fun matches(q:String,mode:SearchMode):List<Entry>{
        val entries=workspace.searchEntries()
        val raw=prefs.getString("aliases","{}").orEmpty()
        val extended=prefs.getBoolean("extendedSearch",true)
        return localSearchIndex.search(entries,raw,extended,q,mode,::aliases)
    }
    private fun currentRecommendations():List<Entry>{
        if(!prefs.getBoolean("recommendUnused",false))return emptyList()
        val entries=workspace.snapshot().filter{workspace.visible(it)&&it.id in catalog&&it.kind==Kind.APP&&!workspace.isArchived(it.id)}
        return UnusedPolicy.candidates(entries,observed(),stats(),System.currentTimeMillis(),prefs.getInt("unusedDays",30))
    }
    private fun recommendations(){
        if(!prefs.getBoolean("recommendUnused",false))return
        if(workspace.locked){documentMessage(R.string.backup_locked);return}
        val suggestions=currentRecommendations()
        recommendationDialogs.show(suggestions.map(::label)){selected->
            if(isDestroyed||isFinishing)return@show
            val ids=if(!workspace.locked)UnusedPolicy.confirmed(suggestions,selected,currentRecommendations()) else null
            if(ids==null||!mutate{workspace.archiveRecommended(ids)}){
                documentMessage(R.string.unused_selection_changed);return@show
            }
            showSettings()
        }
    }
    private fun history()=searchStore.history()
    private fun remember(q:String){if(contactPrefs.getBoolean("recordHistory",true))searchStore.remember(q)}
    private fun hiddenKey(row:SearchRow):String?=when(row){
        is SearchRow.App->if(row.entry.kind==Kind.FOLDER)null else SearchHidden.app(row.entry.id)
        is SearchRow.History->SearchHidden.history(row.query)
        is SearchRow.Contact->SearchHidden.contact(row.hit)
        is SearchRow.Web->SearchHidden.web(row.url)
        is SearchRow.EmbeddedResult->SearchHidden.web(row.hit.url)
        else->null
    }
    private fun searchRowMenu(row:SearchRow,stillVisible:()->Boolean={true}){
        val key=hiddenKey(row) ?: return
        if(row is SearchRow.Contact&&(!stillVisible()||!contactsEnabled()||!ContactSearch.allowed(this)))return
        searchCancelSubmission?.invoke()
        val menu=SearchRowMenu.create(row,::label,::getString) ?: return
        searchDialogs.rowMenu(menu){action->
            if(row is SearchRow.Contact&&(!stillVisible()||!updateResumed||!contactsEnabled()||!ContactSearch.allowed(this)))return@rowMenu
            if(action==SearchRowAction.HIDE){
                if(hiddenSearch.hide(key,menu.title)){refreshSearchResults();searchUndo?.invoke(key)}
                else Toast.makeText(this,R.string.search_hidden_limit,Toast.LENGTH_SHORT).show()
            }else if(row is SearchRow.App&&action==SearchRowAction.ALIASES)editAliases(row.entry)
            else if(row is SearchRow.Contact&&action==SearchRowAction.COPY_NUMBER){
                val number=SearchSources.dialNumber(row.hit.number)?:return@rowMenu
                try{
                    val clip=android.content.ClipData.newPlainText(getString(R.string.search_contact_copy_number),number)
                    // The sensitive flag also works with Android 13 clipboard
                    // preview without embedding the contact name in the clip.
                    clip.description.extras=android.os.PersistableBundle().apply{
                        putBoolean("android.content.extra.IS_SENSITIVE",true)
                    }
                    getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(clip)
                    if(Build.VERSION.SDK_INT<33)Toast.makeText(this,R.string.search_contact_copied,Toast.LENGTH_SHORT).show()
                }catch(_:Exception){documentMessage(R.string.launch_error)}
            }
            else if(row is SearchRow.EmbeddedResult){
                val url=EmbeddedSearchPolicy.resultUrl(row.hit.url)?:return@rowMenu
                if(action==SearchRowAction.COPY_URL){
                    try{
                        getSystemService(android.content.ClipboardManager::class.java)
                            .setPrimaryClip(android.content.ClipData.newPlainText(row.hit.title,url))
                        if(Build.VERSION.SDK_INT<33)Toast.makeText(this,R.string.search_embedded_copied,Toast.LENGTH_SHORT).show()
                    }catch(_:Exception){documentMessage(R.string.launch_error)}
                }else if(action==SearchRowAction.SAVE_URL){
                    // Explicit user action only; workspace transaction enforces
                    // lock, duplicate and persistence rules.
                    val normalized=WebLink.normalize(url)
                    if(normalized!=null&&workspace.get(WebLink.id(normalized))!=null)
                        documentMessage(R.string.search_embedded_exists)
                    else if(mutate{workspace.createWeb(row.hit.title,url,Workspace.NEW)}){
                        refreshSearchResults()
                        Toast.makeText(this,R.string.web_added,Toast.LENGTH_SHORT).show()
                    }else documentMessage(R.string.search_embedded_save_failed)
                }
            }
        }
    }
    private fun chooseSearchOrder(onChanged:()->Unit){
        searchDialogs.chooseOrder(searchOrder()){order->
            prefs.edit().putString("searchOrder",order.name).apply();onChanged()
        }
    }
    private fun chooseSearchEngine(onChanged:()->Unit){
        searchDialogs.chooseEngine(webEngine()){engine->
            prefs.edit().putString("webSearchEngine",engine.name).apply();onChanged()
        }
    }
    private fun embeddedStatusText(state:EmbeddedSearchSession.State)=getString(when(state){
        EmbeddedSearchSession.State.LOADING->R.string.search_embedded_loading
        EmbeddedSearchSession.State.EMPTY->R.string.search_embedded_empty
        EmbeddedSearchSession.State.PARTIAL_RESULTS->R.string.search_embedded_partial
        EmbeddedSearchSession.State.PARTIAL_EMPTY->R.string.search_embedded_partial_empty
        EmbeddedSearchSession.State.LIMITED->R.string.search_embedded_limited
        EmbeddedSearchSession.State.FORBIDDEN->R.string.search_embedded_forbidden
        EmbeddedSearchSession.State.REDIRECT->R.string.search_embedded_redirect
        EmbeddedSearchSession.State.TLS_ERROR->R.string.search_embedded_tls
        EmbeddedSearchSession.State.TIMEOUT->R.string.search_embedded_timeout
        EmbeddedSearchSession.State.INVALID_RESPONSE->R.string.search_embedded_invalid_response
        else->R.string.search_embedded_error
    })
    internal fun showEmbeddedFilters(onChanged:()->Unit,onSetup:()->Unit):AlertDialog=
        embeddedDialogs.showEmbeddedFilters(onChanged,onSetup)
    private fun configureEmbeddedWeb(onChanged:()->Unit){
        val panel=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(16),dp(8),dp(16),dp(8))}
        panel.addView(text(getString(R.string.search_embedded_notice)))
        val endpoint=EditText(this).apply{
            isSingleLine=true;inputType=android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            filters=arrayOf(android.text.InputFilter.LengthFilter(512))
            hint="https://search.example.org";setText(embeddedEndpoint().orEmpty())
        }
        panel.addView(endpoint)
        val controls=embeddedDialogs.addEmbeddedFilterControls(panel,embeddedOptions())
        panel.addView(text(getString(R.string.search_embedded_filter_notice)))
        val status=text(getString(R.string.search_embedded_probe_notice))
        val test=Button(this).apply{setText(R.string.search_embedded_test);isAllCaps=false;minHeight=dp(48)}
        panel.addView(test);panel.addView(status)
        val scroll=ScrollView(this).apply{addView(panel)}
        val probe=EmbeddedSearchSession()
        val previousCancel=searchCancelWeb
        var changed=false
        val dialog=AlertDialog.Builder(this).setTitle(R.string.search_embedded_settings).setView(scroll)
            .setPositiveButton(android.R.string.ok,null)
            .setNeutralButton(R.string.search_embedded_disable){_,_->
                cancelEmbeddedWeb()
                contactPrefs.edit().remove("embeddedWebEndpoint").remove("embeddedWebVisible").apply();changed=true
            }.setNegativeButton(android.R.string.cancel,null).create()
        fun resetProbe(){
            probe.clear()
            test.setText(R.string.search_embedded_test)
            status.text=getString(R.string.search_embedded_probe_notice)
        }
        val cancelProbe:()->Unit={resetProbe()}
        searchCancelWeb=cancelProbe
        endpoint.addTextChangedListener(object:TextWatcher{
            override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){}
            override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){cancelEmbeddedWeb()}
            override fun afterTextChanged(s:Editable?){}
        })
        test.setOnClickListener{
            if(probe.state==EmbeddedSearchSession.State.LOADING){cancelEmbeddedWeb();return@setOnClickListener}
            val valid=EmbeddedSearchPolicy.endpoint(endpoint.text.toString())
            if(valid==null){endpoint.error=getString(R.string.search_embedded_invalid);return@setOnClickListener}
            if(!updateResumed||!dialog.isShowing)return@setOnClickListener
            cancelEmbeddedWeb()
            val language=EmbeddedSearchPolicy.language(resources.configuration.locales[0].language)
            val token=probe.begin(valid,EmbeddedSearchPolicy.PROBE_QUERY,language)
            test.setText(R.string.search_embedded_cancel)
            status.text=embeddedStatusText(probe.state)
            val client=embeddedWebClientForTest
            try{
                webRequest=webWorker.submit{
                    val response=runCatching{
                        if(client!=null)client(valid,token.query,language,1,EmbeddedSearchOptions.DEFAULT)
                        else EmbeddedWebSearch.search(valid,token.query,language)
                    }
                    handler.post{
                        if(!dialog.isShowing||!updateResumed||isDestroyed||
                            EmbeddedSearchPolicy.endpoint(endpoint.text.toString())!=valid)return@post
                        val error=response.exceptionOrNull()?.let(EmbeddedWebSearch::failureState)
                        if(probe.complete(token,response.getOrDefault(EmbeddedSearchResponse(emptyList())),error)){
                            webRequest=null
                            test.setText(R.string.search_embedded_test)
                            status.text=when(probe.state){
                                EmbeddedSearchSession.State.RESULTS,EmbeddedSearchSession.State.EMPTY->
                                    getString(R.string.search_embedded_probe_ok,probe.hits.size)
                                EmbeddedSearchSession.State.PARTIAL_RESULTS,EmbeddedSearchSession.State.PARTIAL_EMPTY->
                                    getString(R.string.search_embedded_probe_partial,probe.hits.size)
                                else->embeddedStatusText(probe.state)
                            }
                        }
                    }
                }
            }catch(_:java.util.concurrent.RejectedExecutionException){
                if(probe.complete(token,emptyList(),EmbeddedSearchSession.State.ERROR)){
                    test.setText(R.string.search_embedded_test);status.text=embeddedStatusText(probe.state)
                }
            }
        }
        dialog.setOnDismissListener{
            // A setup dialog temporarily owns the shared worker's cancel hook.
            // Never overwrite a newer search's hook if the screen was replaced.
            if(searchCancelWeb===cancelProbe){
                cancelEmbeddedWeb()
                searchCancelWeb=previousCancel
            }
            if(changed)onChanged()
        }
        dialog.setOnShowListener{
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{
                val valid=EmbeddedSearchPolicy.endpoint(endpoint.text.toString())
                if(valid==null){endpoint.error=getString(R.string.search_embedded_invalid);return@setOnClickListener}
                cancelEmbeddedWeb()
                embeddedSettings.storeEmbeddedOptions(contactPrefs.edit().putString("embeddedWebEndpoint",valid),controls.selected()).apply()
                changed=true
                dialog.dismiss()
            }
        }
        dialog.show()
    }
    private fun hiddenSearchDialog(){
        searchDialogs.hidden(hiddenSearch.entries(),
            restore={keys->hiddenSearch.restoreAll(keys);refreshSearchResults()},
            clear={hiddenSearch.clear();refreshSearchResults()})
    }
    private fun openSearchIntent(intent:Intent){
        try{
            (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(root.windowToken,0)
            startedExternal=true
            startActivity(intent)
        }catch(e:Exception){startedExternal=false;documentMessage(R.string.launch_error)}
    }
    private fun dialContact(hit:PhoneHit,direct:Boolean,stillVisible:()->Boolean){
        if(!stillVisible()||!updateResumed||!contactsEnabled()||!ContactSearch.allowed(this))return
        val number=SearchSources.dialNumber(hit.number) ?: return
        val uri=Uri.fromParts("tel",number,null)
        if(direct&&checkSelfPermission(android.Manifest.permission.CALL_PHONE)!=android.content.pm.PackageManager.PERMISSION_GRANTED){
            AlertDialog.Builder(this).setMessage(R.string.search_call_permission_notice)
                .setPositiveButton(R.string.search_allow_call){_,_->if(stillVisible()&&updateResumed&&contactsEnabled()&&ContactSearch.allowed(this))requestPermissions(arrayOf(android.Manifest.permission.CALL_PHONE),821)}
                .setNeutralButton(R.string.search_dial){_,_->
                    if(stillVisible()&&updateResumed&&contactsEnabled()&&ContactSearch.allowed(this))openSearchIntent(Intent(Intent.ACTION_DIAL,uri))
                }
                .setNegativeButton(android.R.string.cancel,null).show()
            return
        }
        openSearchIntent(Intent(if(direct)Intent.ACTION_CALL else Intent.ACTION_DIAL,uri))
    }
    private fun enableContactSearch(){
        contactPrefs.edit().putBoolean("enabled",true).apply()
        if(!ContactSearch.allowed(this))requestPermissions(arrayOf(android.Manifest.permission.READ_CONTACTS),820)
        else refreshSearchResults()
    }
    override fun onRequestPermissionsResult(requestCode:Int,permissions:Array<out String>,grantResults:IntArray){
        super.onRequestPermissionsResult(requestCode,permissions,grantResults)
        if(requestCode==820){
            if(!ContactSearch.allowed(this))contactPrefs.edit().putBoolean("enabled",false).apply()
            if(searching)refreshSearchResults()
            else if(settings&&settingsPage==SettingsPage.SEARCH)showSettings()
        }
        // Never initiate a phone call after granting permission: require a fresh explicit tap.
    }
    private fun search(initialQuery:String="",selectionStart:Int=-1,selectionEnd:Int=-1){
        searching=true;settings=false;resetRoot()
        val storedMode=contactPrefs.getString("mode",null)
        var mode=SearchMode.fromStored(storedMode)
        if(storedMode!=null&&storedMode!=mode.name)contactPrefs.edit().putString("mode",mode.name).apply()
        fun order()=if(mode==SearchMode.FULL)searchOrder() else SearchOrder.LOCAL_CONTACT_WEB
        fun modeHint()=getString(when(mode){
            SearchMode.FULL->R.string.search_hint
            SearchMode.APPS->R.string.search_hint_apps
            SearchMode.CONTACTS->R.string.search_hint_contacts
            SearchMode.WEB->R.string.search_hint_web
            SearchMode.SHORTCUTS->R.string.search_hint_shortcuts
        })
        val field=EditText(this).apply {
            id=R.id.search_query;isSaveEnabled=false;hint=modeHint();isSingleLine=true;setTextColor(uiTextColor())
        }
        searchField=field
        val prefix=Button(this).apply{
            id=R.id.search_mode
            text=mode.prefix
            isAllCaps=false
            typeface=android.graphics.Typeface.MONOSPACE
            textSize=16f
            minWidth=0;minimumWidth=0
            minHeight=dp(48);minimumHeight=dp(48)
            setPadding(dp(8),0,dp(8),0)
            contentDescription=getString(R.string.search_mode_description,mode.prefix)
        }
        field.typeface=android.graphics.Typeface.MONOSPACE
        field.minHeight=dp(48)
        val largeText=SearchLayoutPolicy.stack(resources.configuration.screenWidthDp,resources.configuration.fontScale)
        val clearQuery=Button(this).apply{
            text="×";contentDescription=getString(R.string.search_clear_query);isAllCaps=false;minWidth=0;minimumWidth=0;minHeight=dp(48)
            setOnClickListener{field.text.clear();field.requestFocus()}
        }
        val inputRow=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL
            addView(field,LinearLayout.LayoutParams(0,-2,1f));addView(clearQuery,LinearLayout.LayoutParams(dp(48),-2))}
        val commandLine=LinearLayout(this).apply{
            orientation=if(largeText)LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            gravity=Gravity.CENTER_VERTICAL
            addView(prefix,LinearLayout.LayoutParams(if(largeText)-1 else -2,-2))
            addView(inputRow,if(largeText)LinearLayout.LayoutParams(-1,-2) else LinearLayout.LayoutParams(0,-2,1f))
        }
        root.addView(commandLine,LinearLayout.LayoutParams(-1,-2))
        val undo=Button(this).apply{setText(R.string.search_undo_hide);isAllCaps=false;visibility=View.GONE}
        root.addView(undo,LinearLayout.LayoutParams(-1,-2))
        searchUndo={key->
            undo.visibility=View.VISIBLE
            undo.setOnClickListener{hiddenSearch.restore(key);undo.visibility=View.GONE;refreshSearchResults()}
        }
        val results=SearchResultList(this).apply{id=R.id.search_results}
        root.addView(results,LinearLayout.LayoutParams(-1,0,1f))
        var localRows=emptyList<SearchRow>()
        var contactRows=emptyList<SearchRow>()
        var webRows=emptyList<SearchRow>()
        val embedded=EmbeddedSearchSession()
        searchCancelWeb={embedded.clear()}
        fun webProjection(q:String):List<SearchRow>{
            if(!mode.web(webSearchEnabled())||q.isBlank())return emptyList()
            val exclusions=hiddenSearch.exclusions()
            val direct=SearchSources.direct(q)
            val external=SearchSources.web(q,webEngine())
            val endpoint=embeddedEndpoint()
            val query=if(embeddedSettings.visibleInSearch(endpoint))EmbeddedSearchPolicy.query(q) else null
            return buildList{
                if(direct!=null&&!exclusions.contains("web:"){SearchHidden.web(direct)})add(SearchRow.Web(direct,true))
                if(endpoint!=null&&query!=null){
                    val options=embeddedOptions()
                    if(!embedded.matches(endpoint,query,options)||embedded.state==EmbeddedSearchSession.State.IDLE)add(SearchRow.EmbeddedAction)
                    else{
                        for(hit in embedded.hits)if(!exclusions.contains("web:"){SearchHidden.web(hit.url)})
                            add(SearchRow.EmbeddedResult(hit))
                        when(embedded.state){
                            EmbeddedSearchSession.State.LOADING->{
                                add(SearchRow.EmbeddedStatus(embedded.state));add(SearchRow.EmbeddedCancel)
                            }
                            EmbeddedSearchSession.State.RESULTS,EmbeddedSearchSession.State.PARTIAL_RESULTS->{
                                if(embedded.state==EmbeddedSearchSession.State.PARTIAL_RESULTS)
                                    add(SearchRow.EmbeddedStatus(if(none{it is SearchRow.EmbeddedResult})
                                        EmbeddedSearchSession.State.PARTIAL_EMPTY else EmbeddedSearchSession.State.PARTIAL_RESULTS))
                                else if(none{it is SearchRow.EmbeddedResult})add(SearchRow.EmbeddedStatus(EmbeddedSearchSession.State.EMPTY))
                                embedded.pageError?.let{add(SearchRow.EmbeddedStatus(it,page=true))}
                                val nextPage=embedded.nextPage
                                if(nextPage!=null)add(SearchRow.EmbeddedMore(embedded.pageError!=null,nextPage))
                                else if(embedded.reachedPageEnd)add(SearchRow.EmbeddedPageEnd)
                                add(SearchRow.EmbeddedAction)
                            }
                            EmbeddedSearchSession.State.EMPTY,EmbeddedSearchSession.State.PARTIAL_EMPTY->{
                                add(SearchRow.EmbeddedStatus(embedded.state));add(SearchRow.EmbeddedAction)
                            }
                            else->if(embedded.state.isFailure){
                                add(SearchRow.EmbeddedStatus(embedded.state));add(SearchRow.EmbeddedAction)
                            }
                        }
                    }
                    if(embedded.matches(endpoint,query,options)){
                        for(refinement in embedded.refinements)add(SearchRow.EmbeddedRefine(refinement))
                    }
                    add(SearchRow.EmbeddedFilters(options))
                }else if(endpoint==null&&query!=null){
                    add(SearchRow.EmbeddedSetup)
                }
                if(external!=null&&!exclusions.contains("web:"){SearchHidden.web(external)})add(SearchRow.Web(external,false))
            }
        }
        var rows=emptyList<SearchRow>()
        var contactLimit=ContactResultLimits.INITIAL
        var contactsLoading=false
        var contactsUnavailable=false
        var pendingEnter=false
        searchCancelSubmission={pendingEnter=false}
        fun activeSearch()=searching&&updateResumed&&searchField===field&&field.isAttachedToWindow&&!isFinishing&&!isDestroyed
        fun contactVisible(item:SearchRow.Contact)=SearchSubmission.activeContactAction(activeSearch(),
            contactsEnabled()&&ContactSearch.allowed(this),item in contactRows)
        val adapter=object:BaseAdapter(){
            override fun getCount()=rows.size
            override fun getItem(position:Int):SearchRow=rows[position]
            override fun getItemId(position:Int)=position.toLong()
            override fun areAllItemsEnabled()=false
            override fun isEnabled(position:Int)=when(rows[position]){
                SearchRow.ContactLoading,SearchRow.ContactUnavailable,SearchRow.ContactLimited,
                SearchRow.ContactEmpty,SearchRow.ContactShort,SearchRow.ContactDisplayLimit,SearchRow.EmbeddedPageEnd,is SearchRow.EmbeddedStatus->false
                else->true
            }
            override fun getViewTypeCount()=4
            override fun getItemViewType(position:Int)=when(rows[position]){
                is SearchRow.App->1
                is SearchRow.Contact->2
                is SearchRow.EmbeddedResult->3
                else->0
            }
            override fun getView(position:Int,convertView:View?,parent:ViewGroup):View{
                return when(val item=rows[position]){
                    is SearchRow.App->{
                        val e=item.entry
                        val row=convertView as? LinearLayout ?: LinearLayout(this@HomeActivity).apply{
                            orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL
                            minimumHeight=dp(48)
                            addView(BadgeIcon(e),LinearLayout.LayoutParams(dp(42),dp(42)))
                            addView(text(""),LinearLayout.LayoutParams(0,-2,1f))
                        }
                        // The adjacent label already names this result; avoid duplicate focus stops.
                        icon(e,row.getChildAt(0) as BadgeIcon,42,accessible=false)
                        val title=row.getChildAt(1) as TextView
                        val nextLabel=label(e)
                        if(!android.text.TextUtils.equals(title.text,nextLabel))title.text=nextLabel
                        row
                    }
                    is SearchRow.Contact->{
                        val row=convertView as? LinearLayout ?: LinearLayout(this@HomeActivity).apply{
                            orientation=if(largeText)LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
                            gravity=Gravity.CENTER_VERTICAL
                            addView(text("").apply{minHeight=dp(48);isFocusable=true},
                                if(largeText)LinearLayout.LayoutParams(-1,-2)else LinearLayout.LayoutParams(0,-2,1f))
                            addView(Button(this@HomeActivity).apply{
                                setText(R.string.search_call);isAllCaps=false;isFocusable=true;minHeight=dp(48)
                            },LinearLayout.LayoutParams(if(largeText)-1 else -2,-2))
                            descendantFocusability=ViewGroup.FOCUS_AFTER_DESCENDANTS
                        }
                        (row.getChildAt(0) as TextView).apply{
                            text=item.hit.name+"\n"+item.hit.number
                            setOnClickListener{dialContact(item.hit,false){contactVisible(item)}}
                            setOnLongClickListener{if(contactVisible(item)){searchRowMenu(item){contactVisible(item)};true}else false}
                        }
                        (row.getChildAt(1) as Button).apply{
                            contentDescription=getString(R.string.search_call_contact,item.hit.name,item.hit.number)
                            setOnClickListener{dialContact(item.hit,true){contactVisible(item)}}
                        }
                        row
                    }
                    is SearchRow.EmbeddedResult->{
                        val row=convertView as? LinearLayout ?: LinearLayout(this@HomeActivity).apply{
                            orientation=LinearLayout.VERTICAL
                            minimumHeight=dp(48);setPadding(dp(8),dp(8),dp(8),dp(8))
                            addView(text("").apply{
                                setPadding(0,0,0,0);setTypeface(typeface,android.graphics.Typeface.BOLD)
                            })
                            addView(text("").apply{setPadding(0,dp(2),0,0);textSize=13f})
                            addView(text("").apply{setPadding(0,dp(4),0,0);textSize=14f})
                        }
                        (row.getChildAt(0) as TextView).text=item.hit.title
                        (row.getChildAt(1) as TextView).text=buildList{
                            add(item.hit.host)
                            item.hit.category?.takeIf{it!=EmbeddedCategory.GENERAL}?.let{add(embeddedCategoryLabel(it))}
                            item.hit.publishedDay?.let{add(getString(R.string.search_embedded_published,it))}
                        }.joinToString(" · ")
                        (row.getChildAt(2) as TextView).apply{
                            text=item.hit.snippet
                            visibility=if(item.hit.snippet.isBlank())View.GONE else View.VISIBLE
                        }
                        row
                    }
                    else->(convertView as? TextView ?: text("")).apply{
                        text=when(item){
                            is SearchRow.History->item.query
                            is SearchRow.Web->if(item.direct)getString(R.string.search_open_url,field.text.toString().trim()) else getString(R.string.search_engine_query,webEngine().displayName,field.text.toString().trim())
                            is SearchRow.EmbeddedRefine->getString(if(item.value.correction)
                                R.string.search_embedded_correction else R.string.search_embedded_suggestion,item.value.query)
                            is SearchRow.EmbeddedFilters->getString(R.string.search_embedded_filters_summary,
                                embeddedCategoryLabel(item.options.category),embeddedPeriodLabel(item.options.period),
                                embeddedSafeLabel(item.options.safeSearch))
                            SearchRow.EmbeddedSetup->getString(R.string.search_embedded_setup_action)
                            is SearchRow.EmbeddedMore->getString(if(item.retry)R.string.search_embedded_page_retry else R.string.search_embedded_more,
                                item.page,EmbeddedSearchPolicy.MAX_PAGES)
                            SearchRow.EmbeddedPageEnd->getString(R.string.search_embedded_page_end)
                            SearchRow.EmbeddedAction->getString(R.string.search_embedded_action)
                            SearchRow.EmbeddedCancel->getString(R.string.search_embedded_cancel)
                            is SearchRow.EmbeddedStatus->if(item.page&&item.state==EmbeddedSearchSession.State.PARTIAL_EMPTY)
                                getString(R.string.search_embedded_page_partial_retry) else embeddedStatusText(item.state)
                            SearchRow.ContactPermission->getString(R.string.search_enable_contacts)
                            SearchRow.ContactLoading->getString(R.string.search_contacts_loading)
                            SearchRow.ContactUnavailable->getString(R.string.search_contacts_unavailable)
                            SearchRow.ContactRetry->getString(R.string.search_contacts_retry)
                            SearchRow.ContactLimited->getString(R.string.search_contacts_limited)
                            SearchRow.ContactEmpty->getString(R.string.search_contacts_empty)
                            SearchRow.ContactShort->getString(R.string.search_contacts_short)
                            is SearchRow.ContactMore->getString(R.string.search_contacts_more,item.nextLimit)
                            SearchRow.ContactDisplayLimit->getString(R.string.search_contacts_display_limit,ContactResultLimits.MAX)
                            else->""
                        }
                    }
                }
            }
        }
        fun publish(reset:Boolean=false,icons:CatalogIconChanges=CatalogIconChanges.NONE){
            // Preserve a visible row and its offset during background catalog/contact updates.
            // New queries and explicit mode changes intentionally start at the top.
            val first=results.firstVisiblePosition
            val endAnchor=if(!reset&&results.hasEndAnchor())rows.lastOrNull()else null
            val anchor=if(!reset&&results.childCount>0)rows.getOrNull(first)else null
            val offset=results.getChildAt(0)?.top ?: 0
            // No actionable web row is inserted above an unfinished contact query.
            val sourceOrder=order()
            val groups=sourceOrder.sources.mapNotNull{source->
                val group=when(source){
                    SearchTarget.LOCAL->localRows
                    SearchTarget.CONTACT->contactRows
                    SearchTarget.WEB->if(contactsLoading&&sourceOrder.contactsBeforeWeb())emptyList() else webRows
                    else->emptyList()
                }
                group.takeIf{it.isNotEmpty()}
            }
            val next=SearchRows.join(groups)
            // Do not trigger AbsListView's data-change layout for an identical
            // projection unless an affected app/pinned icon changed independently.
            // Explicit queries still rebind their query-dependent labels.
            if(!reset&&rows==next&&
                (icons==CatalogIconChanges.NONE||next.none{it is SearchRow.App&&icons.affectsRow(it.entry.kind,it.entry.id)})){
                // Equal logical rows may still be affected by pending IME
                // traversal. Retain the observed end without a data-change
                // notification or unnecessary layout.
                if(endAnchor!=null)results.retainObservedEnd()
                return
            }
            if(reset)results.resetForQuery()
            else if(endAnchor==null||next.lastOrNull()!=endAnchor)results.releaseEnd()
            rows=next
            adapter.notifyDataSetChanged()
            if(reset)results.setSelection(0)
            else if(endAnchor!=null&&rows.lastOrNull()==endAnchor){
                results.preserveEnd()
            }else if(anchor!=null&&rows.isNotEmpty()){
                val index=rows.indexOf(anchor).takeIf{it>=0} ?: first.coerceIn(0,rows.lastIndex)
                results.setSelectionFromTop(index,offset-results.paddingTop)
            }
        }
        // Contact rows expose distinct focusable actions; the local result row
        // still opens through ListView's item click or the command's Enter path.
        results.itemsCanFocus=true
        results.adapter=adapter
        fun startEmbedded(more:Boolean=false){
            val endpoint=embeddedEndpoint()?:return
            if(!embeddedSettings.visibleInSearch(endpoint))return
            val query=EmbeddedSearchPolicy.query(field.text.toString())?:return
            if(!searching||!updateResumed||!mode.web(webSearchEnabled()))return
            val options=embeddedOptions()
            if(embedded.state==EmbeddedSearchSession.State.LOADING&&embedded.matches(endpoint,query,options))return
            val language=EmbeddedSearchPolicy.language(resources.configuration.locales[0].language)
            val request=if(more)embedded.beginMore(endpoint,query,language,options)?:return else{
                cancelEmbeddedWeb()
                embedded.begin(endpoint,query,language,options)
            }
            val previousUrls=if(more)embedded.hits.mapTo(HashSet()){it.url}else emptySet()
            webRows=webProjection(field.text.toString());publish()
            val client=embeddedWebClientForTest
            try{
                webRequest=webWorker.submit{
                    val response=runCatching{
                        if(client!=null)client(endpoint,query,language,request.page,request.options)
                        else EmbeddedWebSearch.search(endpoint,query,language,request.page,previousUrls,request.options)
                    }
                    handler.post{
                        if(isDestroyed||!searching||!updateResumed||searchField!==field||!field.isAttachedToWindow||
                            !mode.web(webSearchEnabled())||!embeddedSettings.visibleInSearch(endpoint)||embeddedEndpoint()!=endpoint||embeddedOptions()!=request.options||
                            EmbeddedSearchPolicy.query(field.text.toString())!=query)return@post
                        val error=response.exceptionOrNull()?.let(EmbeddedWebSearch::failureState)
                        if(embedded.complete(request,response.getOrDefault(EmbeddedSearchResponse(emptyList())),error)){
                            webRequest=null
                            webRows=webProjection(field.text.toString());publish()
                        }
                    }
                }
            }catch(_:java.util.concurrent.RejectedExecutionException){
                if(embedded.complete(request,emptyList(),EmbeddedSearchSession.State.ERROR)){
                    webRows=webProjection(field.text.toString());publish()
                }
            }
        }
        fun refreshEmbeddedRows(){
            if(!searching||searchField!==field||isDestroyed)return
            webRows=webProjection(field.text.toString());publish()
        }
        fun setupEmbeddedFromSearch(){
            if(!searching||searchField!==field||!mode.web(webSearchEnabled())||!embeddedSettings.visibleInSearch())return
            cancelEmbeddedWeb()
            refreshEmbeddedRows()
            configureEmbeddedWeb{refreshEmbeddedRows()}
        }
        fun openRow(item:SearchRow){
            if(!activeSearch()||item !in rows)return
            pendingEnter=false
            when(item){
                is SearchRow.History->{field.setText(item.query);field.setSelection(field.length())}
                is SearchRow.App->{if(item.entry.kind!=Kind.FOLDER){remember(field.text.toString().trim());open(item.entry)}}
                is SearchRow.Contact->dialContact(item.hit,false){contactVisible(item)}
                is SearchRow.Web->openSearchIntent(Intent(Intent.ACTION_VIEW,Uri.parse(item.url)).addCategory(Intent.CATEGORY_BROWSABLE))
                is SearchRow.EmbeddedResult->EmbeddedSearchPolicy.resultUrl(item.hit.url)?.let{
                    openSearchIntent(Intent(Intent.ACTION_VIEW,Uri.parse(it)).addCategory(Intent.CATEGORY_BROWSABLE))
                }
                is SearchRow.EmbeddedRefine->{
                    // Refine locally only. A second explicit submit is needed
                    // before any further network request.
                    val endpoint=embeddedEndpoint()
                    val current=EmbeddedSearchPolicy.query(field.text.toString())
                    val safe=EmbeddedSearchPolicy.refinement(item.value.query)
                    if(endpoint!=null&&current!=null&&safe!=null&&
                        embedded.matches(endpoint,current,embeddedOptions())&&item.value in embedded.refinements){
                        field.setText(safe);field.setSelection(field.length())
                    }
                }
                is SearchRow.EmbeddedFilters->{
                    if(!mode.web(webSearchEnabled())||embeddedEndpoint()==null)return
                    showEmbeddedFilters(onChanged={
                        cancelEmbeddedWeb();refreshEmbeddedRows()
                    },onSetup={setupEmbeddedFromSearch()})
                }
                SearchRow.EmbeddedSetup->setupEmbeddedFromSearch()
                is SearchRow.EmbeddedMore->if(item.page==embedded.nextPage)startEmbedded(true)
                SearchRow.EmbeddedPageEnd->Unit
                SearchRow.EmbeddedAction->startEmbedded()
                SearchRow.EmbeddedCancel->{
                    if(embedded.cancelMore())interruptEmbeddedWeb()else cancelEmbeddedWeb()
                    webRows=webProjection(field.text.toString());publish()
                }
                is SearchRow.EmbeddedStatus->Unit
                SearchRow.ContactPermission->enableContactSearch()
                SearchRow.ContactRetry->if(mode.contacts(contactsEnabled())&&contactsEnabled()&&ContactSearch.allowed(this))refreshSearchResults()
                is SearchRow.ContactMore->{
                    if(item in contactRows&&item.nextLimit==ContactResultLimits.next(contactLimit)&&
                        mode.contacts(contactsEnabled())&&contactsEnabled()&&ContactSearch.allowed(this)){
                        contactLimit=item.nextLimit
                        refreshSearchResults()
                    }
                }
                SearchRow.ContactLoading,SearchRow.ContactUnavailable,SearchRow.ContactLimited,SearchRow.ContactEmpty,SearchRow.ContactShort,SearchRow.ContactDisplayLimit->Unit
            }
        }
        results.onItemClickListener=AdapterView.OnItemClickListener{_,_,i,_->rows.getOrNull(i)?.let(::openRow)}
        results.onItemLongClickListener=AdapterView.OnItemLongClickListener{_,_,i,_->
            rows.getOrNull(i)?.takeIf{activeSearch()&&hiddenKey(it)!=null}?.let{item->
                searchRowMenu(item){activeSearch()&&item in rows};true
            } ?: false
        }
        fun submit():Boolean{
            if(!activeSearch()||field.text.toString().isBlank())return false
            val firstLocal=SearchRows.firstLocal(localRows)
            val firstContact=contactRows.firstOrNull{it is SearchRow.Contact}
            val firstWeb=webRows.firstOrNull{it!==SearchRow.EmbeddedCancel&&it !is SearchRow.EmbeddedRefine&&it !is SearchRow.EmbeddedMore&&it !is SearchRow.EmbeddedFilters&&it!==SearchRow.EmbeddedSetup&&it!==SearchRow.EmbeddedPageEnd&&(it !is SearchRow.EmbeddedStatus||it.state==EmbeddedSearchSession.State.LOADING)}
            when(SearchSubmission.target(firstLocal!=null,firstContact!=null,firstWeb!=null,contactsLoading,contactsUnavailable,order())){
                SearchTarget.LOCAL->openRow(requireNotNull(firstLocal))
                SearchTarget.CONTACT->openRow(requireNotNull(firstContact))
                SearchTarget.WEB->openRow(requireNotNull(firstWeb))
                SearchTarget.WAIT->{pendingEnter=true;return true}
                SearchTarget.NONE->return true
            }
            pendingEnter=false
            return true
        }
        fun update(q:String,reset:Boolean=true,icons:CatalogIconChanges=CatalogIconChanges.NONE){
            val started=SystemClock.elapsedRealtime()
            val phaseObserver=if(reset&&mode==SearchMode.APPS&&q.isNotBlank())searchPhaseObserverForTest else null
            var matchNs=0L;var projectionNs=0L
            clearQuery.isEnabled=q.isNotEmpty()
            val exclusions=hiddenSearch.exclusions()
            cancelContactSearch()
            if(reset){cancelEmbeddedWeb();contactLimit=ContactResultLimits.INITIAL}
            localRows=emptyList();contactRows=emptyList();webRows=emptyList();contactsLoading=false;contactsUnavailable=false;pendingEnter=false
            if(q.isBlank()){
                val emptyMode=runCatching{EmptySearch.valueOf(prefs.getString("emptySearch","HISTORY") ?: "HISTORY")}.getOrDefault(EmptySearch.HISTORY)
                if(mode==SearchMode.FULL&&emptyMode==EmptySearch.HISTORY)localRows=history().filterNot{exclusions.contains("history:"){SearchHidden.history(it)}}.map{SearchRow.History(it)}
                else if(mode!=SearchMode.CONTACTS&&mode!=SearchMode.WEB){
                    val entries=workspace.searchEntries().asSequence().filter{mode.allows(it.kind)&&!exclusions.contains("app:"){SearchHidden.app(it.id)}}
                    localRows=SearchRows.local(if(emptyMode==EmptySearch.HISTORY)
                        EmptySearchRanking.alphabetical(entries,30)
                    else UsageRanking.rank(entries,stats(),emptyMode==EmptySearch.FREQUENT,30))
                }
                if(mode==SearchMode.CONTACTS){
                    contactRows=listOf(if(!contactsEnabled()||!ContactSearch.allowed(this))SearchRow.ContactPermission else SearchRow.ContactShort)
                }
            }else{
                if(mode!=SearchMode.CONTACTS){
                    val matchStart=if(phaseObserver!=null)SystemClock.elapsedRealtimeNanos()else 0L
                    val matched=matches(q,mode)
                    val projectionStart=if(phaseObserver!=null)SystemClock.elapsedRealtimeNanos()else 0L
                    localRows=SearchRows.local(if(!exclusions.hasNamespace("app:"))matched
                        else buildList{
                            for(entry in matched)if(!exclusions.contains("app:"){SearchHidden.app(entry.id)})add(entry)
                        })
                    if(phaseObserver!=null){
                        matchNs=projectionStart-matchStart
                        projectionNs=SystemClock.elapsedRealtimeNanos()-projectionStart
                    }
                }
                if(mode.web(webSearchEnabled())){
                    webRows=webProjection(q)
                }
                if(mode.contacts(contactsEnabled())&&contactsEnabled()&&ContactSearch.allowed(this)&&SearchSubmission.contactQueryReady(q)){
                    val signal=android.os.CancellationSignal()
                    val limit=contactLimit
                    contactsLoading=true
                    contactRows=listOf(SearchRow.ContactLoading)
                    contactSignal=signal
                    val job=Runnable{
                        contactPending=null
                        if(signal.isCanceled||isDestroyed)return@Runnable
                        contactWorker.execute{
                            val found=runCatching{ContactSearch.find(applicationContext,q,signal,limit){hit->exclusions.contains("contact:"){SearchHidden.contact(hit)}}}
                            handler.post{
                                if(!signal.isCanceled&&contactSignal===signal&&searching&&updateResumed&&field.isAttachedToWindow&&
                                    field.text.toString()==q&&mode.contacts(contactsEnabled())){
                                    contactSignal=null
                                    contactsLoading=false
                                    val permitted=contactsEnabled()&&ContactSearch.allowed(this)
                                    val result=found.getOrNull()
                                    contactsUnavailable=!permitted||result==null||result.truncated
                                    contactRows=if(!permitted)listOf(SearchRow.ContactPermission)
                                        else SearchRows.contacts(result,mode==SearchMode.CONTACTS,limit)
                                    publish()
                                    // An incomplete/failed higher-priority contact scan
                                    // must never turn Enter into a web request.
                                    if(pendingEnter){pendingEnter=false;submit()}
                                }
                            }
                        }
                    }
                    contactPending=job;handler.postDelayed(job,180)
                }else if(mode.contacts(contactsEnabled())&&(!contactsEnabled()||!ContactSearch.allowed(this))){
                    contactsUnavailable=true
                    contactRows=listOf(SearchRow.ContactPermission)
                }else if(mode.contacts(contactsEnabled())&&!SearchSubmission.contactQueryReady(q)){
                    contactsUnavailable=true
                    if(mode==SearchMode.CONTACTS)contactRows=listOf(SearchRow.ContactShort)
                }
            }
            val publishStart=if(phaseObserver!=null)SystemClock.elapsedRealtimeNanos()else 0L
            publish(reset,icons)
            if(phaseObserver!=null)phaseObserver(matchNs,projectionNs,SystemClock.elapsedRealtimeNanos()-publishStart)
            searchSamples.add(SystemClock.elapsedRealtime()-started)
        }
        field.imeOptions=android.view.inputmethod.EditorInfo.IME_ACTION_GO
        field.setOnEditorActionListener{_,action,event->
            val enter=event?.keyCode==KeyEvent.KEYCODE_ENTER&&event.action==KeyEvent.ACTION_UP
            if(action==android.view.inputmethod.EditorInfo.IME_ACTION_GO||enter)submit() else false
        }
        fun selectMode(next:SearchMode){
            mode=next
            contactPrefs.edit().putString("mode",mode.name).apply()
            prefix.text=mode.prefix
            field.hint=modeHint()
            prefix.contentDescription=getString(R.string.search_mode_description,mode.prefix)
        }
        prefix.setOnLongClickListener{
            pendingEnter=false
            if(mode==SearchMode.WEB)chooseSearchEngine{update(field.text.toString())}
            else chooseSearchOrder{update(field.text.toString())}
            true
        }
        prefix.setOnClickListener{
            pendingEnter=false
            val popup=PopupMenu(this,prefix)
            SearchMode.entries.forEachIndexed{i,item->
                popup.menu.add(0,i,i,item.prefix+"  "+getString(when(item){
                    SearchMode.FULL->R.string.search_mode_full
                    SearchMode.APPS->R.string.search_mode_apps
                    SearchMode.CONTACTS->R.string.search_mode_contacts
                    SearchMode.WEB->R.string.search_mode_web
                    SearchMode.SHORTCUTS->R.string.search_mode_shortcuts
                })).apply{isCheckable=true;isChecked=item==mode}
            }
            popup.setOnMenuItemClickListener{selected->
                val next=SearchMode.entries.getOrNull(selected.itemId) ?: return@setOnMenuItemClickListener false
                selectMode(next)
                field.requestFocus()
                update(field.text.toString())
                true
            }
            popup.show()
        }
        var consumingPrefix=false
        field.addTextChangedListener(object:TextWatcher{
            override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){}
            override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){}
            override fun afterTextChanged(s:Editable?){
                if(consumingPrefix||s==null)return
                val command=SearchMode.typedPrefix(s)
                if(command!=null){
                    consumingPrefix=true
                    try{selectMode(command);s.delete(0,SearchMode.prefixLength(s,command))}finally{consumingPrefix=false}
                }
                update(s.toString())
            }
        })
        searchRefresh={icons->update(field.text.toString(),reset=false,icons=icons)}
        if(initialQuery.isNotEmpty())field.setText(initialQuery) else update("")
        field.requestFocus()
        val end=field.length()
        val start=if(selectionStart<0)end else selectionStart.coerceIn(0,end)
        val finish=if(selectionEnd<0)start else selectionEnd.coerceIn(0,end)
        field.setSelection(start,finish)
        field.post{
            if(searching&&searchField===field&&field.isAttachedToWindow&&!isFinishing)
                (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(field,InputMethodManager.SHOW_IMPLICIT)
        }
    }
    private fun button(label:Int,action:()->Unit){
        val view=settingsMaterial.button(DpMaterial.Action.ROW).apply{
            setText(label)
            setOnClickListener{action()}
        }
        (settingsBody?:root).addView(view,settingsMaterial.fullWidth(4))
    }
    private fun toggle(label:Int,checked:Boolean,action:(Boolean)->Unit){
        val view=settingsMaterial.toggle().apply{
            setText(label)
            background=settingsMaterial.shape(settingsMaterial.colors.container,16)
            isChecked=checked
            setOnCheckedChangeListener{_,v->action(v)}
        }
        (settingsBody?:root).addView(view,settingsMaterial.fullWidth(4))
    }
    private fun settingInfo(value:String)=settingsMaterial.text(DpMaterial.Type.SUPPORT,settingsMaterial.colors.secondaryText).apply{
        text=value
        setLinkTextColor(settingsMaterial.colors.primary)
        setPaddingRelative(dp(14),dp(8),dp(14),dp(12))
    }
    private enum class SettingsPage(val title:Int,val icon:Int){
        WORKSPACE(R.string.settings_workspace,R.drawable.ic_dp_workspace),
        FOLDERS(R.string.settings_folders,R.drawable.ic_dp_folder),
        SEARCH(R.string.settings_search,R.drawable.ic_dp_search),
        APPEARANCE(R.string.settings_appearance,R.drawable.ic_dp_appearance),
        SYSTEM(R.string.settings_system,R.drawable.ic_dp_system),
        DATA(R.string.settings_data,R.drawable.ic_dp_data),
        ABOUT(R.string.settings_about,R.drawable.ic_dp_info)
    }
    private var settingsPage:SettingsPage?=null
    private fun showSettings(){
        if(!settings)settingsPage=null
        settings=true;searching=false;resetRoot()
        val page=settingsPage
        val material=settingsMaterial
        root.setBackgroundColor(material.colors.surface)
        val body=material.column().apply{
            val pad=maxOf(dp(12),(PlatformWindow.current(this@HomeActivity).bounds.width()-dp(640))/2)
            setPadding(pad,dp(8),pad,dp(16))
        }
        settingsBody=body
        root.addView(ScrollView(this).apply{addView(body)},LinearLayout.LayoutParams(-1,0,1f))
        if(page!=null)body.addView(material.button(DpMaterial.Action.TEXT).apply{
            setText(R.string.settings_back)
            gravity=Gravity.START or Gravity.CENTER_VERTICAL
            setOnClickListener{settingsPage=null;showSettings()}
        },material.fullWidth())
        body.addView(material.text(DpMaterial.Type.TITLE).apply{
            setText(page?.title?:R.string.settings)
            setPaddingRelative(dp(12),dp(10),dp(12),dp(18))
        })
        if(page==null){
            for(item in SettingsPage.entries){
                body.addView(material.button(DpMaterial.Action.ROW).apply{
                    setText(item.title)
                    minHeight=dp(64)
                    setCompoundDrawablesRelativeWithIntrinsicBounds(item.icon,0,R.drawable.ic_dp_next,0)
                    compoundDrawableTintList=android.content.res.ColorStateList.valueOf(material.colors.primary)
                    compoundDrawablePadding=dp(16)
                    setOnClickListener{settingsPage=item;showSettings()}
                },material.fullWidth(6))
            }
            return
        }
        when(page){
            SettingsPage.WORKSPACE->{
                button(R.string.accessible_preset){applyAccessiblePreset()}
                button(R.string.sort_desktop_apps){sortDesktopDialog()}
                toggle(R.string.setup_auto_categories,prefs.getBoolean("autoCategories",true)){prefs.edit().putBoolean("autoCategories",it).apply()}
                toggle(R.string.locked,workspace.locked){workspace.locked=it;persist();showSettings()}
                toggle(R.string.show_new,workspace.showNew){mutate{workspace.setNewVisible(it) && (!it||!fixedRequested()||workspace.fitsRoot(orientation(),geometry().second))};showSettings()}
                toggle(R.string.fixed_desktop,fixedRequested()){v->
                    if(!workspace.locked&&(!v||workspace.fitsRoot(orientation(),geometry().second)))prefs.edit().putBoolean("fixedDesktop",v).apply()
                    else Toast.makeText(this,R.string.fixed_overflow,Toast.LENGTH_SHORT).show()
                    showSettings()
                }
                toggle(R.string.independent_layout,prefs.getBoolean("independentLayout",true)){v->
                    if(!workspace.locked)prefs.edit().putBoolean("independentLayout",v).apply();showSettings()
                }
                button(R.string.cell_size){chooseSize("cellDp",intArrayOf(40,48,56,64,72),cellDp(),true)}
                button(R.string.icon_size){chooseSize("iconDp",intArrayOf(20,24,28,32,36,40),iconDp(),false)}
                toggle(R.string.edge_auto,prefs.getBoolean("edgeAuto",true)){v->
                    if(!workspace.locked){
                        val before=prefs.getBoolean("edgeAuto",true)
                        prefs.edit().putBoolean("edgeAuto",v).apply()
                        if(fixedRequested()&&!workspace.fitsRoot(orientation(),geometry().second)){
                            prefs.edit().putBoolean("edgeAuto",before).apply();documentMessage(R.string.fixed_overflow)
                        }
                    }
                    showSettings()
                }
                button(R.string.edge_left){chooseSize("edgeLeft",intArrayOf(0,8,12,16,24,32,48),prefs.getInt("edgeLeft",12),false)}
                button(R.string.edge_right){chooseSize("edgeRight",intArrayOf(0,8,12,16,24,32,48),prefs.getInt("edgeRight",12),false)}
                toggle(R.string.restore_reinstalled,workspace.restoreReinstalled){workspace.restoreReinstalled=it;persist()}
                button(R.string.orientation_mode){
                    if(!workspace.locked){
                        val values=arrayOf("AUTO","PORTRAIT","LANDSCAPE")
                        val labels=arrayOf(getString(R.string.orientation_auto),getString(R.string.orientation_portrait),getString(R.string.orientation_landscape))
                        AlertDialog.Builder(this).setSingleChoiceItems(labels,values.indexOf(prefs.getString("orientationMode","AUTO"))){d,i->
                            prefs.edit().putString("orientationMode",values[i]).apply();d.dismiss();applyOrientation()
                        }.show()
                    }
                }
                button(R.string.collision){
                    AlertDialog.Builder(this).setSingleChoiceItems(arrayOf(getString(R.string.swap),getString(R.string.append),getString(R.string.shift)),workspace.collision.ordinal){d,i->
                        if(!workspace.locked){workspace.collision=Collision.values()[i];persist()};d.dismiss()
                    }.setNegativeButton(android.R.string.cancel,null).show()
                }
            }
            SettingsPage.FOLDERS->{
                button(R.string.folder_open_position){
                    workspaceDialogs.openFolderPosition(FolderOpenPosition.fromStored(prefs.getString("folderOpenPosition",null))){position->
                        if(!isDestroyed&&!isFinishing){prefs.edit().putString("folderOpenPosition",position.name).apply();showSettings()}
                    }
                }
                toggle(R.string.quick_enabled,prefs.getBoolean("quickEnabled",true)){prefs.edit().putBoolean("quickEnabled",it).apply()}
                toggle(R.string.flat_folder,prefs.getBoolean("flatFolder",false)){prefs.edit().putBoolean("flatFolder",it).apply()}
                toggle(R.string.quick_row,prefs.getBoolean("quickRow",false)){prefs.edit().putBoolean("quickRow",it).apply()}
                button(R.string.open_new){currentFolder=Workspace.NEW;render()}
                button(R.string.open_archive){currentFolder=Workspace.ARCHIVE;render()}
                button(R.string.add_web){webDialog()}
            }
            SettingsPage.SEARCH->{
                toggle(R.string.search_hidden,workspace.includeHidden){workspace.includeHidden=it;persist()}
                button(R.string.search_hidden_manage){hiddenSearchDialog()}
                button(R.string.search_order_title){chooseSearchOrder{showSettings()}}
                body.addView(settingInfo(getString(R.string.search_order_current,searchOrderLabel(searchOrder()))))
                button(R.string.empty_search){
                    val modes=EmptySearch.values()
                    val labels=arrayOf(getString(R.string.search_history),getString(R.string.search_recent),getString(R.string.search_frequent))
                    val current=modes.indexOfFirst{it.name==prefs.getString("emptySearch","HISTORY")}.coerceAtLeast(0)
                    AlertDialog.Builder(this).setSingleChoiceItems(labels,current){d,i->prefs.edit().putString("emptySearch",modes[i].name).apply();d.dismiss()}.show()
                }
                toggle(R.string.extended_search,prefs.getBoolean("extendedSearch",true)){prefs.edit().putBoolean("extendedSearch",it).apply()}
                toggle(R.string.search_contacts,contactsEnabled()){v->if(v)enableContactSearch() else{contactPrefs.edit().putBoolean("enabled",false).apply();cancelContactSearch()}}
                if(contactsEnabled()&&!ContactSearch.allowed(this))button(R.string.search_enable_contacts){enableContactSearch()}
                toggle(R.string.search_web,webSearchEnabled()){contactPrefs.edit().putBoolean("web",it).apply()}
                button(R.string.search_engine){chooseSearchEngine{showSettings()}}
                body.addView(settingInfo(getString(R.string.search_engine_current,webEngine().displayName)))
                toggle(R.string.search_embedded_visible,embeddedSettings.visibleInSearch()){visible->
                    embeddedSettings.setVisibleInSearch(visible)
                    if(!visible)cancelEmbeddedWeb()
                }
                button(R.string.search_embedded_settings){configureEmbeddedWeb{showSettings()}}
                body.addView(settingInfo(embeddedEndpoint()?.let{getString(R.string.search_embedded_current,it)}?:getString(R.string.search_embedded_off)))
                if(embeddedEndpoint()!=null){
                    val options=embeddedOptions()
                    body.addView(settingInfo(getString(R.string.search_embedded_filter_summary,
                        embeddedPeriodLabel(options.period),embeddedSafeLabel(options.safeSearch))))
                    body.addView(settingInfo(getString(R.string.search_embedded_category_current,embeddedCategoryLabel(options.category))))
                }
                toggle(R.string.system_usage,prefs.getBoolean("systemUsage",false)){v->
                    prefs.edit().putBoolean("systemUsage",v).apply()
                    if(v&&!systemUsage.allowed())runCatching{startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))}
                    refresh()
                }
                toggle(R.string.recommend_unused,prefs.getBoolean("recommendUnused",false)){prefs.edit().putBoolean("recommendUnused",it).apply()}
                button(R.string.unused_period){
                    val values=intArrayOf(7,14,30,60,90,180)
                    AlertDialog.Builder(this).setSingleChoiceItems(values.map{getString(R.string.days,it)}.toTypedArray(),values.indexOf(prefs.getInt("unusedDays",30))){d,i->
                        prefs.edit().putInt("unusedDays",values[i]).apply();d.dismiss()
                    }.show()
                }
                button(R.string.unused_recommendations){
                    if(prefs.getBoolean("recommendUnused",false))recommendations()
                    else Toast.makeText(this,R.string.enable_recommendations,Toast.LENGTH_SHORT).show()
                }
                toggle(R.string.search_record_history,contactPrefs.getBoolean("recordHistory",true)){v->contactPrefs.edit().putBoolean("recordHistory",v).apply()}
                button(R.string.clear_history){
                    AlertDialog.Builder(this).setMessage(R.string.search_clear_history_confirm)
                        .setPositiveButton(android.R.string.ok){_,_->prefs.edit().remove("history").apply()}
                        .setNegativeButton(android.R.string.cancel,null).show()
                }
                button(R.string.clear_usage){prefs.edit().remove("launchStats").apply()}
            }
            SettingsPage.APPEARANCE->{
                button(R.string.wallpaper){wallpaper()}
                button(R.string.icon_pack){chooseIconPack()}
                button(R.string.individual_icons){chooseAppIcon()}
                button(R.string.widgets){widgetMenu()}
                toggle(R.string.hide_status,hideStatus()){v->
                    if(!workspace.locked)prefs.edit().putBoolean("hideStatus",v).apply()
                    showSettings()
                }
                button(R.string.wallpaper_dim){choosePercent()}
                button(R.string.ui_theme){
                    val values=arrayOf("DARK","LIGHT")
                    val labels=arrayOf(getString(R.string.theme_dark),getString(R.string.theme_light))
                    AlertDialog.Builder(this).setSingleChoiceItems(labels,values.indexOf(prefs.getString("uiTheme","DARK"))){d,i->
                        prefs.edit().putString("uiTheme",values[i]).apply();d.dismiss();recreate()
                    }.show()
                }
                toggle(R.string.dock_enabled,dockEnabled()){v->
                    if(!workspace.locked){
                        prefs.edit().putBoolean("dockEnabled",v).apply()
                        if(v&&fixedRequested()&&!workspace.fitsRoot(orientation(),geometry().second)){
                            prefs.edit().putBoolean("dockEnabled",false).apply()
                            documentMessage(R.string.fixed_overflow)
                        }
                    };showSettings()
                }
                button(R.string.dock_mode){
                    val modes=DockMode.values()
                    val labels=arrayOf(getString(R.string.dock_manual),getString(R.string.search_recent),getString(R.string.search_frequent))
                    AlertDialog.Builder(this).setSingleChoiceItems(labels,dockMode().ordinal){d,i->
                        if(!workspace.locked)prefs.edit().putString("dockMode",modes[i].name).apply()
                        d.dismiss()
                    }.show()
                }
                button(R.string.dock_select){selectDock()}
                button(R.string.badge_mode){
                    val modes=BadgeMode.values()
                    val labels=arrayOf(getString(R.string.badge_off),getString(R.string.badge_dot),getString(R.string.badge_count))
                    AlertDialog.Builder(this).setSingleChoiceItems(labels,badgeMode().ordinal){d,i->
                        prefs.edit().putString("badgeMode",modes[i].name).apply()
                        if(i==0)NotificationBadges.replace(emptyMap())
                        else if(!NotificationBadges.allowed(this))runCatching{startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))}
                        d.dismiss()
                    }.show()
                }
                button(R.string.workspace_tint){
                    val values=arrayOf("SLATE","BLACK","BLUE","GREEN")
                    val labels=arrayOf(getString(R.string.tint_slate),getString(R.string.tint_black),getString(R.string.tint_blue),getString(R.string.tint_green))
                    AlertDialog.Builder(this).setSingleChoiceItems(labels,values.indexOf(prefs.getString("workspaceTint","SLATE"))){d,i->
                        prefs.edit().putString("workspaceTint",values[i]).apply();d.dismiss()
                    }.show()
                }
            }
            SettingsPage.SYSTEM->{
                button(R.string.setup_title){openSetup()}
                button(R.string.app_language){languageMenu()}
                button(R.string.nav_title){NavigationSettings.show(this)}
                toggle(R.string.other_profiles,prefs.getBoolean("otherProfiles",false)){v->
                    if(v){
                        AlertDialog.Builder(this).setMessage(R.string.other_profiles_notice)
                            .setPositiveButton(android.R.string.ok){_,_->prefs.edit().putBoolean("otherProfiles",true).apply();markCatalogDirty();refresh();showSettings()}
                            .setNegativeButton(android.R.string.cancel){_,_->showSettings()}.setOnCancelListener{showSettings()}.show()
                    }else{
                        prefs.edit().putBoolean("otherProfiles",false).apply()
                        markCatalogDirty();hideSecondaryUntilScan();refresh();showSettings()
                    }
                }
                button(R.string.profile_status){showProfileStatus()}
                button(R.string.default_home){
                    if(Build.VERSION.SDK_INT>=29){
                        val roles=getSystemService(RoleManager::class.java)
                        if(roles.isRoleAvailable(RoleManager.ROLE_HOME)&&!roles.isRoleHeld(RoleManager.ROLE_HOME)) startActivity(roles.createRequestRoleIntent(RoleManager.ROLE_HOME))
                        else startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
                    }else startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
                }
            }
            SettingsPage.ABOUT->{
                body.addView(settingInfo(getString(R.string.about_description)))
                body.addView(settingInfo("dpsmpx · GPL-3.0-only"))
                body.addView(settingInfo("https://github.com/dpsmpx/DP_Launcher").apply{
                    android.text.util.Linkify.addLinks(this,android.text.util.Linkify.WEB_URLS)
                })
                val notice=runCatching{assets.open("category_sources.txt").bufferedReader().use{it.readText()}}.getOrNull()
                body.addView(settingInfo(notice?:getString(R.string.about_categories_missing)).apply{
                    android.text.util.Linkify.addLinks(this,android.text.util.Linkify.WEB_URLS)
                    setTextIsSelectable(true)
                })
                button(R.string.about_licenses){
                    val licenses=runCatching{assets.open("category_licenses.txt").bufferedReader().use{it.readText()}}.getOrDefault(getString(R.string.about_categories_missing))
                    AlertDialog.Builder(this).setTitle(R.string.about_licenses).setMessage(licenses)
                        .setPositiveButton(android.R.string.ok,null).show()
                }
                body.addView(settingInfo("AndroidX Media3 — Apache-2.0\nhttps://github.com/androidx/media").apply{
                    android.text.util.Linkify.addLinks(this,android.text.util.Linkify.WEB_URLS)
                })
            }
            SettingsPage.DATA->{
                button(R.string.backup_title){backupMenu()}
                button(R.string.updates_title){updateController.showMenu()}
                button(R.string.performance_title){performanceDialog()}
            }
        }
    }
    private val systemSettingsDialogs by lazy{SystemSettingsDialogs(this)}
    private fun showProfileStatus(){
        systemSettingsDialogs.profile(profileSummary,profileScanCompleted,prefs.getBoolean("otherProfiles",false)){
            if(!isDestroyed&&!isFinishing){markCatalogDirty();hideSecondaryUntilScan();refresh()}
        }
    }
    private fun applyAccessiblePreset(){
        if(workspace.locked){documentMessage(R.string.unlock_layout);return}
        if(fixedRequested()&&!workspace.fitsRoot(orientation(),geometry(56).second)){
            documentMessage(R.string.fixed_overflow);return
        }
        prefs.edit().putInt("cellDp",56).putInt("iconDp",32).apply()
        documentMessage(R.string.accessible_applied)
        showSettings()
    }
    private fun performanceDialog(){
        val snapshot=PerformanceDiagnostic(
            apps=workspace.snapshot().count{it.kind==Kind.APP},pssMiB=android.os.Debug.getPss()/1024.0,
            created=createdCells,reused=reusedCells,render=renderSamples.summary(),folderFirst=firstFolderSamples.summary(),
            folderRepeat=repeatFolderSamples.summary(),wallpaperWork=wallpaperTiming.work.summary(),wallpaperFps=wallpaperTiming.fps(),
            search=searchSamples.summary(),scan=scanSamples.summary(),categoryLookup=categoryLookupSamples.summary(),
            category=lastCategoryLookup?.let{CategoryDiagnostic(it.packages,it.batchQueries,it.singleQueries,it.available)},
            reconcile=reconcileSamples.summary(),reconcileNoOps=reconcileNoOps,
            icons=CacheDiagnostic.from(iconCache.size(),iconCache.hitCount(),iconCache.missCount(),iconHitBaseline,iconMissBaseline),
            pinned=CacheDiagnostic.from(pinnedIconCache.size(),pinnedIconCache.hitCount(),pinnedIconCache.missCount(),pinnedHitBaseline,pinnedMissBaseline),
            catalogDelta=catalogDeltaCount,selectiveRemovals=iconSelectiveRemovals,firstReadyMs=firstReadyMs
        )
        systemSettingsDialogs.performance(snapshot){
            if(!isDestroyed&&!isFinishing){
                wallpaperTiming.clear();renderSamples.clear();firstFolderSamples.clear();repeatFolderSamples.clear();seenFolders.clear();lastRenderedFolder=null
                searchSamples.clear();scanSamples.clear();categoryLookupSamples.clear();lastCategoryLookup=null;reconcileSamples.clear();reconcileNoOps=0;createdCells=0;reusedCells=0;resetIconDiagnostics()
            }
        }
    }
    private fun languageMenu(){
        systemSettingsDialogs.language(AppLanguage.selected(this)){choice->
            if(!isDestroyed&&!isFinishing&&AppLanguage.selected(this)!=choice){
                AppLanguage.set(this,choice);if(Build.VERSION.SDK_INT<33)recreate()
            }
        }
    }
    private fun widgetMenu(){
        if(workspace.locked){documentMessage(R.string.backup_locked);return}
        if(!widgetShelf.recordsReadable()){widgetDialogs.damagedRecords();return}
        if(widgetShelf.hasPending()){
            val repair=widgetShelf.pendingNeedsRepair()
            val opened=widgetShelf.pendingSnapshot()
            widgetDialogs.pending(repair){
                if(widgetShelf.hasPending()&&widgetShelf.pendingSnapshot()==opened&&widgetShelf.pendingNeedsRepair()==repair){
                    val ok=if(repair)widgetShelf.discardUnverifiedPending() else widgetShelf.cancelPending()
                    if(ok)widgetMenu() else documentMessage(R.string.widget_failed)
                }else documentMessage(R.string.widget_failed)
            }
            return
        }
        widgetDialogs.menu(widgetShelf.bindings(),orientation(),::addWidgetDialog,::widgetHealthDialog,::editWidgetDialog)
    }
    private fun widgetHealthDialog(){
        widgetDialogs.health(widgetShelf.bindings(),widgetShelf.isListening()){
            if(activityStarted&&widgetShelf.hasWork())widgetShelf.start()
            if(!searching&&!settings&&!inlineSession.active&&!tracking&&drag==null&&quickFolder==null)render(preserveGrid=true)
            widgetHealthDialog()
        }
    }
    private fun addWidgetDialog(){
        if(workspace.locked||widgetShelf.hasPending()||!widgetShelf.recordsReadable())return
        if(widgetShelf.records().size>=WidgetRecord.MAX_COUNT){documentMessage(R.string.widget_limit);return}
        val providers=widgetShelf.providers()
        if(providers.isEmpty()){documentMessage(R.string.widget_none);return}
        widgetDialogs.pickProvider(providers,::chooseWidgetWidth)
    }
    private fun chooseWidgetWidth(selected:android.appwidget.AppWidgetProviderInfo){
        widgetDialogs.chooseWidth widthChoice@{half->
            if(workspace.locked||widgetShelf.hasPending()||!widgetShelf.recordsReadable())return@widthChoice
            if(widgetShelf.records().size>=WidgetRecord.MAX_COUNT){documentMessage(R.string.widget_limit);return@widthChoice}
            val info=widgetShelf.currentProvider(selected.provider)
            if(info==null){documentMessage(R.string.widget_provider_changed);return@widthChoice}
            val proposed=widgetTile(WidgetRecord(-1,160,half),info,cellDp())
            if(!widgetFits(widgetShelf.records(),proposed)){documentMessage(R.string.widget_no_space);return@widthChoice}
            runCatching{widgetShelf.begin(info,half);advanceWidget()}.onFailure{
                widgetShelf.cancelPending();documentMessage(R.string.widget_failed)
            }
        }
    }
    private fun editWidgetDialog(id:Int){
        val records=widgetShelf.records()
        val index=records.indexOfFirst{it.id==id}
        if(index<0||workspace.locked)return
        val record=records[index]
        val openedOrientation=orientation()
        val info=widgetShelf.info(id)
        val choices=WidgetEditChoices.actions(info!=null,info==null&&widgetShelf.recoveryProvider(id)!=null,
            info!=null&&info.resizeMode and android.appwidget.AppWidgetProviderInfo.RESIZE_VERTICAL!=0,
            record.slot(openedOrientation)!=null,index,records.size)
        fun unchanged()=WidgetEditChoices.current(record,widgetShelf.records().singleOrNull{it.id==id},openedOrientation,orientation())
        fun liveProvider()=widgetShelf.info(id)?.takeIf{it.provider==info?.provider}
        widgetDialogs.edit(info?.let{widgetShelf.label(it)} ?: widgetShelf.savedProviderName(id) ?: getString(R.string.widget_unavailable),choices) action@{action->
            if(!unchanged()){documentMessage(R.string.widget_no_space);return@action}
            if(info!=null&&action!=WidgetEditAction.REMOVE&&liveProvider()==null){
                documentMessage(R.string.widget_provider_changed);return@action
            }
            when(action){
                WidgetEditAction.RECOVER->recoverWidgetDialog(id)
                WidgetEditAction.HEALTH->widgetHealthDialog()
                WidgetEditAction.REMOVE->widgetDialogs.confirmRemove{
                    if(unchanged()){
                        if(!widgetShelf.remove(id))documentMessage(R.string.widget_failed)
                        render()
                    }else documentMessage(R.string.widget_no_space)
                }
                WidgetEditAction.WIDTH->widgetDialogs.editWidth(record.half(openedOrientation)){half->
                    val live=liveProvider()
                    if(unchanged()&&live!=null&&(record.slot(openedOrientation)==null||
                        live.resizeMode and android.appwidget.AppWidgetProviderInfo.RESIZE_HORIZONTAL!=0))
                        changeWidget(record.withHalf(openedOrientation,half).withSpan(openedOrientation,null))
                    else documentMessage(R.string.widget_no_space)
                }
                WidgetEditAction.HEIGHT->widgetDialogs.editHeight(record.height(openedOrientation)){height->
                    val live=liveProvider()
                    if(unchanged()&&live!=null&&live.resizeMode and android.appwidget.AppWidgetProviderInfo.RESIZE_VERTICAL!=0)
                        changeWidget(record.withHeight(openedOrientation,height))
                    else documentMessage(R.string.widget_no_space)
                }
                WidgetEditAction.PLACE->chooseWidgetPosition(id)
                WidgetEditAction.INLINE->openInlineWidgetEdit(id)
                WidgetEditAction.GRID->editWidgetGrid(id)
                WidgetEditAction.SHELF->if(!returnWidgetToShelf(id))documentMessage(R.string.widget_no_space)
                WidgetEditAction.UP->moveWidget(id,-1)
                WidgetEditAction.DOWN->moveWidget(id,1)
            }
        }
    }
    /** Returns the actual confirmation dialog; also exercised by disposable device QA. */
    internal fun recoverWidgetDialog(id:Int):AlertDialog?{
        if(workspace.locked||widgetShelf.hasPending())return null
        val record=widgetShelf.records().singleOrNull{it.id==id} ?: return null
        val provider=widgetShelf.recoveryProvider(id) ?: run{documentMessage(R.string.widget_provider_changed);return null}
        return widgetDialogs.recover(widgetShelf.label(provider)) confirm@{
            if(workspace.locked||widgetShelf.hasPending())return@confirm
            val live=widgetShelf.recoveryProvider(id)
            if(live==null||live.provider!=provider.provider||widgetShelf.records().singleOrNull{it.id==id}!=record){
                documentMessage(R.string.widget_provider_changed);return@confirm
            }
            if(!widgetFits(widgetShelf.records(),widgetTile(record,live,cellDp()),id)){
                documentMessage(R.string.widget_no_space);return@confirm
            }
            runCatching{widgetShelf.begin(live,replacement=id);advanceWidget()}.onFailure{
                widgetShelf.cancelPending();documentMessage(R.string.widget_failed)
            }
        }
    }
    internal fun returnWidgetToShelf(id:Int):Boolean{
        if(workspace.locked)return false
        val records=widgetShelf.records()
        val record=records.firstOrNull{it.id==id} ?: return false
        val o=orientation()
        if(record.slot(o)==null||widgetShelf.info(id)==null)return false
        val candidate=record.at(o,null)
        val (w,h)=workspaceArea(cellDp())
        val oldPlan=widgetDesktop(w,h,cellDp(),widgetTiles(records,cellDp()))
        val tiles=widgetTiles(records.map{if(it.id==id)candidate else it},cellDp())
        val plan=widgetDesktop(w,h,cellDp(),tiles)
        if(!widgetChangeAllowed(oldPlan,plan,tiles.map{it.id}.toSet(),id,requireShelf=true))return false
        if(!widgetShelf.update(candidate))return false
        currentFolder=Workspace.ROOT;render();return true
    }
    internal fun placeWidgetInGrid(id:Int,slot:Int):Boolean{
        if(workspace.locked)return false
        val records=widgetShelf.records()
        val record=records.firstOrNull{it.id==id} ?: return false
        val tiles=widgetTiles(records,cellDp())
        val (w,h)=workspaceArea(cellDp())
        val plan=widgetDesktop(w,h,cellDp(),tiles.map{if(it.id==id)it.copy(anchor=slot)else it})
        val before=widgetDesktop(w,h,cellDp(),tiles)
        if(plan.grid.none{it.id==id}||!widgetChangeAllowed(before,plan,tiles.map{it.id}.toSet(),id))return false
        if(!widgetShelf.update(record.at(orientation(),slot)))return false
        currentFolder=Workspace.ROOT
        render()
        return true
    }
    private fun closeInlineEditor(resumeRefresh:Boolean=true,restoreScroll:Boolean=true){
        inlineSession.close(if(::root.isInitialized)root else null,widgetScrollGrid,restoreScroll)
        if(resumeRefresh&&refreshAfterGesture){refreshAfterGesture=false;refresh()}
    }
    private fun openInlineWidgetEdit(id:Int){
        if(workspace.locked)return
        currentFolder=Workspace.ROOT
        if(!searching&&!settings&&startInlineWidgetEdit(id))return
        render()
        val frame=surface
        frame.viewTreeObserver.addOnPreDrawListener(object:ViewTreeObserver.OnPreDrawListener{
            override fun onPreDraw():Boolean{
                val observer=frame.viewTreeObserver
                if(observer.isAlive)observer.removeOnPreDrawListener(this)
                frame.post{
                    if(frame===surface&&!isFinishing&&!isDestroyed&&updateResumed&&!startInlineWidgetEdit(id))
                        documentMessage(R.string.widget_no_space)
                }
                return true
            }
        })
    }
    internal fun startInlineWidgetEdit(id:Int):Boolean{
        if(workspace.locked||searching||settings||!ready||currentFolder!=Workspace.ROOT||inlineSession.active)return false
        val host=inlineWidgetHosts[id] ?: return false
        val content=host.parent as? ViewGroup ?: return false
        if(content.width<=0||host.width<=0||host.height<=0)return false
        val scroll=widgetScrollGrid
        val viewport:View=scroll ?: content
        val records=widgetShelf.records()
        val record=records.firstOrNull{it.id==id} ?: return false
        val info=widgetShelf.info(id) ?: return false
        val o=orientation()
        val fixed=fixedRequested()
        val cell=cellDp()
        val (w,h)=workspaceArea(cell)
        val tiles=widgetTiles(records,cell)
        val layout=widgetDesktop(w,h,cell,tiles)
        val initial=layout.grid.firstOrNull{it.id==id} ?: return false
        val logical=if(scroll==null)layout.metrics else layout.metrics.copy(
            rows=(content.height/layout.metrics.rowHeight).coerceAtLeast(layout.metrics.rows),remainder=0)
        if(initial.slots(logical.columns).last()>=logical.capacity)return false
        val horizontal=info.resizeMode and android.appwidget.AppWidgetProviderInfo.RESIZE_HORIZONTAL!=0
        val vertical=info.resizeMode and android.appwidget.AppWidgetProviderInfo.RESIZE_VERTICAL!=0
        val originalScroll=scroll?.scrollY
        if(scroll!=null&&WindowHitBounds.visible(window.decorView,host)==null)
            scroll.scrollTo(0,host.top)
        fun candidate(rect:WidgetGridCell):WidgetRecord?{
            if((!horizontal&&rect.columns!=initial.columns)||(!vertical&&rect.rows!=initial.rows))return null
            val height=if(rect.rows==initial.rows)record.height(o) else WidgetGridDraft.heightDp(rect.rows,cell) ?: return null
            val next=record.at(o,rect.anchor).withHeight(o,if(rect.rows==initial.rows)(if(o==Orientation.PORTRAIT)record.portraitHeight else record.landscapeHeight)else height)
                .withSpan(o,if(rect.columns==initial.columns)record.span(o)else rect.columns)
            val plan=widgetDesktop(w,h,cell,tiles.map{if(it.id==id)widgetTile(next,info,cell)else it})
            return next.takeIf{widgetChangeAllowed(layout,plan,layout.ids(),id)&&plan.grid.firstOrNull{it.id==id}==rect&&plan.metrics==layout.metrics}
        }
        val editorSurface=surface
        val geometry=InlineEditorGeometry(window.decorView,editorSurface,host,content,viewport,logical)
        clearGesture()
        val chrome=InlineEditorChrome(this,logical,R.string.widget_inline_hint,R.string.widget_remove)
        val layer=chrome.layer
        val removeAction:()->Unit=removeAction@{
            if(!inlineSession.isCurrent(layer))return@removeAction
            AlertDialog.Builder(this).setMessage(R.string.widget_remove_confirm)
                .setPositiveButton(android.R.string.ok){_,_->
                    if(!inlineSession.isCurrent(layer))return@setPositiveButton
                    val live=widgetShelf.records().firstOrNull{it.id==id}
                    if(workspace.locked||live!=record||widgetShelf.info(id)?.provider!=info.provider||
                        !widgetShelf.remove(id))documentMessage(R.string.widget_failed)
                    else {closeInlineEditor(false);render();if(refreshAfterGesture){refreshAfterGesture=false;refresh()}}
                }.setNegativeButton(android.R.string.cancel,null).show()
        }
        val editor=WidgetInlineEditorView(this,initial,horizontal,vertical,{if(surface===editorSurface)geometry.current() else null},
            {delta->scroll?.scrollBy(0,delta)},remove=removeAction){rect->
            val valid=candidate(rect)!=null;chrome.describe(rect,valid);valid
        }
        chrome.populate(editor,root,window.decorView,host,viewport,
            cancel={if(inlineSession.isCurrent(layer))closeInlineEditor()},secondary=removeAction)
        chrome.applyButton.setOnClickListener{
            if(!inlineSession.isCurrent(layer))return@setOnClickListener
            val rect=editor.draft
            val (nowW,nowH)=workspaceArea(cellDp())
            val current=widgetShelf.records()
            val next=if(editor.valid&&!workspace.locked&&orientation()==o&&fixedRequested()==fixed&&
                cellDp()==cell&&w==nowW&&h==nowH&&current==records)candidate(rect)else null
            val liveInfo=widgetShelf.info(id)
            val live=if(next!=null&&liveInfo!=null&&liveInfo.provider==info.provider&&
                WidgetGridDraft.resizeAllowed(initial,rect,
                    liveInfo.resizeMode and android.appwidget.AppWidgetProviderInfo.RESIZE_HORIZONTAL!=0,
                    liveInfo.resizeMode and android.appwidget.AppWidgetProviderInfo.RESIZE_VERTICAL!=0)){
                val plan=widgetDesktop(nowW,nowH,cell,widgetTiles(current.map{if(it.id==id)next else it},cell))
                plan.grid.firstOrNull{it.id==id}==rect&&widgetChangeAllowed(layout,plan,layout.ids(),id)&&plan.metrics==layout.metrics
            }else false
            if(next==null||!live||!widgetShelf.update(next)){
                chrome.describe(rect,false);documentMessage(R.string.widget_no_space);return@setOnClickListener
            }
            val offset=scroll?.scrollY ?: 0
            closeInlineEditor(false,restoreScroll=false)
            render()
            widgetScrollGrid?.let{grid->grid.post{if(widgetScrollGrid===grid)grid.scrollTo(0,offset)}}
            if(refreshAfterGesture){refreshAfterGesture=false;refresh()}
        }
        return inlineSession.open(root,editorSurface,layer,editor,scroll,originalScroll)
    }
    private val widgetPlacementDialogs by lazy{WidgetPlacementDialogs(this,::dp)}
    private fun editWidgetGrid(id:Int){
        if(workspace.locked)return
        val fixed=fixedRequested()
        val records=widgetShelf.records()
        val record=records.firstOrNull{it.id==id} ?: return
        val info=widgetShelf.info(id) ?: return
        val o=orientation()
        val cell=cellDp()
        val (w,h)=workspaceArea(cell)
        val tiles=widgetTiles(records,cell)
        val planner=widgetPlanner(cell)
        val layout=planner.desktop(w,h,tiles)
        val initial=layout.grid.firstOrNull{it.id==id} ?: run{
            documentMessage(R.string.widget_no_space);return
        }
        val preview=WidgetPlacementDraft.preview(layout.metrics,initial,fixed) ?: run{
            documentMessage(R.string.widget_no_space);return
        }
        val horizontal=info.resizeMode and android.appwidget.AppWidgetProviderInfo.RESIZE_HORIZONTAL!=0
        val vertical=info.resizeMode and android.appwidget.AppWidgetProviderInfo.RESIZE_VERTICAL!=0
        val openedEntries=workspace.snapshot()
        val openedShowNew=workspace.showNew
        val occupied=workspace.children(Workspace.ROOT,o,visibleOnly=false).mapTo(hashSetOf()){it.slot(o)}
        layout.grid.filter{it.id!=id}.forEach{occupied.addAll(it.slots(layout.metrics.columns))}
        val expected=layout.ids()
        fun proposed(rect:WidgetGridCell):WidgetRecord?{
            val candidate=WidgetPlacementDraft.record(record,o,cell,initial,rect,horizontal,vertical) ?: return null
            val changed=tiles.map{if(it.id==id)widgetTile(candidate,info,cell)else it}
            val plan=planner.desktop(w,h,changed)
            return candidate.takeIf{planner.changeAllowed(layout,plan,expected,id)&&plan.grid.firstOrNull{it.id==id}==rect&&plan.metrics==layout.metrics}
        }
        widgetPlacementDialogs.grid(preview,occupied,initial,horizontal,vertical,{proposed(it)!=null}) commit@{draft->
            val current=widgetShelf.records()
            val liveInfo=widgetShelf.info(id)
            val candidate=if(!workspace.locked&&fixedRequested()==fixed&&orientation()==o&&cellDp()==cell&&
                workspaceArea(cell)==(w to h)&&current==records&&workspace.snapshot()==openedEntries&&workspace.showNew==openedShowNew&&
                widgetTiles(current,cell)==tiles)proposed(draft)else null
            val live=if(candidate!=null&&liveInfo!=null&&liveInfo.provider==info.provider&&
                WidgetGridDraft.resizeAllowed(initial,draft,
                    liveInfo.resizeMode and android.appwidget.AppWidgetProviderInfo.RESIZE_HORIZONTAL!=0,
                    liveInfo.resizeMode and android.appwidget.AppWidgetProviderInfo.RESIZE_VERTICAL!=0)){
                val currentPlanner=widgetPlanner(cell)
                val plan=currentPlanner.desktop(w,h,widgetTiles(current.map{if(it.id==id)candidate else it},cell))
                plan.grid.firstOrNull{it.id==id}==draft&&currentPlanner.changeAllowed(layout,plan,expected,id)&&plan.metrics==layout.metrics
            }else false
            if(candidate==null||!live||!widgetShelf.update(candidate)){
                documentMessage(R.string.widget_no_space);return@commit false
            }
            currentFolder=Workspace.ROOT;render();true
        }
    }
    private fun chooseWidgetPosition(id:Int){
        if(workspace.locked)return
        val fixed=fixedRequested()
        val records=widgetShelf.records()
        val record=records.firstOrNull{it.id==id} ?: return
        val provider=widgetShelf.info(id)?.provider ?: return
        val o=orientation()
        val cell=cellDp()
        val (w,h)=workspaceArea(cell)
        val tiles=widgetTiles(records,cell)
        val openedEntries=workspace.snapshot()
        val openedShowNew=workspace.showNew
        val choices=widgetPlanner(cell).anchors(w,h,tiles,id)
        if(choices.isEmpty()){documentMessage(R.string.widget_no_space);return}
        widgetPlacementDialogs.positions(choices,record.slot(o)){slot->
            if(!workspace.locked&&fixedRequested()==fixed&&orientation()==o&&cellDp()==cell&&
                workspaceArea(cell)==(w to h)&&widgetShelf.records()==records&&workspace.snapshot()==openedEntries&&
                workspace.showNew==openedShowNew&&widgetShelf.info(id)?.provider==provider&&widgetTiles(records,cell)==tiles){
                if(!placeWidgetInGrid(id,slot))documentMessage(R.string.widget_no_space)
            }else documentMessage(R.string.widget_no_space)
        }
    }
    private fun widgetEditFits(before:List<WidgetRecord>,after:List<WidgetRecord>,editedId:Int?=null):Boolean{
        val (w,h)=workspaceArea(cellDp())
        val oldPlan=widgetDesktop(w,h,cellDp(),widgetTiles(before,cellDp()))
        val tiles=widgetTiles(after,cellDp())
        val plan=widgetDesktop(w,h,cellDp(),tiles)
        // Explicit edits cannot silently displace an already visible grid widget
        // or hide a bound provider. Passive screen changes may still use fallback.
        return widgetChangeAllowed(oldPlan,plan,tiles.map{it.id}.toSet(),editedId)
    }
    private fun changeWidget(record:WidgetRecord){
        if(workspace.locked)return
        val records=widgetShelf.records()
        if(records.none{it.id==record.id})return
        if(!widgetEditFits(records,records.map{if(it.id==record.id)record else it},record.id)){
            documentMessage(R.string.widget_no_space);return
        }
        if(!widgetShelf.update(record))documentMessage(R.string.widget_failed)
        render()
    }
    private fun moveWidget(id:Int,delta:Int){
        if(workspace.locked)return
        val before=widgetShelf.records()
        val from=before.indexOfFirst{it.id==id}
        val to=from+delta
        if(delta !in listOf(-1,1)||from<0||to !in before.indices)return
        val after=before.toMutableList()
        java.util.Collections.swap(after,from,to)
        if(!widgetEditFits(before,after)){documentMessage(R.string.widget_no_space);return}
        if(!widgetShelf.move(id,delta))documentMessage(R.string.widget_failed)
        render()
    }
    private fun advanceWidget(){
        val info=widgetShelf.pendingInfo()
        if(info==null){
            widgetShelf.requestBind()
        }else if(info.configure!=null){
            widgetShelf.requestConfigure()
        }else completeWidget()
    }
    private fun completeWidget(){
        val info=widgetShelf.pendingInfo()
        val pending=widgetShelf.pendingRecord()
        if(workspace.locked||info==null||!pending.valid()||
            !widgetFits(widgetShelf.records(),widgetTile(pending,info,cellDp()),widgetShelf.pendingReplacement())||!widgetShelf.commit()){
            widgetShelf.cancelPending();documentMessage(R.string.widget_failed);return
        }
        if(activityStarted)widgetShelf.start()
        currentFolder=Workspace.ROOT
        render()
    }
    private fun widgetResult(requestCode:Int,resultCode:Int,data:Intent?){
        if(!widgetShelf.matchesRequest(requestCode))return
        // Some configure activities omit the ID. The durable per-binding request code
        // already identifies the transaction. An explicitly malformed extra is not absence.
        val id=runCatching{
            val extras=data?.extras
            val key=android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID
            @Suppress("DEPRECATION")
            if(extras?.containsKey(key)==true)extras.get(key) as? Int else widgetShelf.pendingId()
        }.getOrNull() ?: return
        // A delayed result for another binding must not cancel the current request.
        if(!WidgetProviderSearch.matchesPendingResult(widgetShelf.pendingId(),id))return
        if(loadFailed||resultCode!=RESULT_OK||workspace.locked||widgetShelf.pendingInfo()==null){
            widgetShelf.cancelPending();return
        }
        runCatching{
            if(widgetShelf.isBindRequest(requestCode))advanceWidget() else completeWidget()
        }.onFailure{widgetShelf.cancelPending();documentMessage(R.string.widget_failed)}
    }
    private val iconDialogs by lazy{IconSettingsDialogs(this,::dp,::documentMessage)}
    private fun chooseAppIcon(){
        if(workspace.locked){documentMessage(R.string.backup_locked);return}
        val entries=workspace.snapshot().filter{it.kind==Kind.APP&&!ProfileIdentity.secondary(it.id)&&it.id in catalog}
            .sortedWith(compareBy<Entry>{it.label.lowercase(java.util.Locale.ROOT)}.thenBy{it.id})
        if(entries.isEmpty())return
        iconDialogs.apps(entries.map{label(it)+" ("+it.id.removePrefix(ProfileIdentity.PERSONAL)+")"}){index->editAppIcon(entries[index])}
    }
    private fun editAppIcon(e:Entry){
        if(workspace.locked||e.kind!=Kind.APP||ProfileIdentity.secondary(e.id)||workspace.get(e.id)==null)return
        val current=runCatching{IconOverrideCodec.decode(overrideRaw())[e.id]}.getOrNull()
        iconDialogs.mode(label(e),IconChoiceMode.from(current)){mode->
            when(mode){
                IconChoiceMode.INHERIT->saveAppIcon(e.id,null)
                IconChoiceMode.SYSTEM->saveAppIcon(e.id,IconOverride(null,null))
                IconChoiceMode.PACK->chooseAppIconPack(e)
            }
        }
    }
    private fun chooseAppIconPack(e:Entry){
        val component=catalog[e.id]?.firstOrNull()?.componentName ?: return
        worker.execute{
            val choices=IconPack.discover(this)
            runOnUiThread{
                if(isDestroyed||isFinishing||workspace.locked||workspace.get(e.id)==null)return@runOnUiThread
                if(choices.isEmpty()){documentMessage(R.string.icon_pack_missing);return@runOnUiThread}
                iconDialogs.appPack(choices){pkg->
                    worker.execute{
                        val pack=IconPack.load(this,pkg)
                        runOnUiThread{
                            if(isDestroyed||isFinishing||workspace.locked||workspace.get(e.id)==null)return@runOnUiThread
                            if(pack==null)documentMessage(R.string.icon_pack_missing)
                            else chooseDrawable(e.id,pkg,pack,pack.mappedName(component).orEmpty())
                        }
                    }
                }
            }
        }
    }
    private fun chooseDrawable(id:String,pkg:String,pack:IconPack,initial:String){
        if(workspace.locked)return
        iconDialogs.query(initial){q->
            if(!workspace.locked)worker.execute{
                val matches=pack.names(q)
                runOnUiThread{
                    if(isDestroyed||isFinishing||workspace.locked||workspace.get(id)==null)return@runOnUiThread
                    if(matches.isEmpty()){documentMessage(R.string.icon_no_matches);chooseDrawable(id,pkg,pack,q);return@runOnUiThread}
                    iconDialogs.matches(matches,{chooseDrawable(id,pkg,pack,q)}){chosen->
                        val drawable=pack.drawable(chosen)
                        if(drawable==null)documentMessage(R.string.icon_no_matches)
                        else iconDialogs.preview(chosen,drawable){saveAppIcon(id,IconOverride(pkg,chosen))}
                    }
                }
            }
        }
    }
    private fun saveAppIcon(id:String,value:IconOverride?){
        if(workspace.locked||workspace.get(id)?.kind!=Kind.APP||ProfileIdentity.secondary(id))return
        val result=runCatching{
            val map=IconOverrideCodec.decode(overrideRaw()).toMutableMap()
            if(value==null)map.remove(id)else map[id]=value
            val raw=IconOverrideCodec.encode(map)
            check(prefs.edit().putString("iconOverrides",raw).commit())
        }
        if(result.isFailure){documentMessage(R.string.icon_override_failed);return}
        iconCache.remove(id);markCatalogDirty();refresh()
    }
    private fun chooseIconPack(){
        worker.execute{
            val choices=IconPack.discover(this)
            runOnUiThread{
                if(isDestroyed||!settings)return@runOnUiThread
                iconDialogs.globalPack(choices,selectedIconPack()){id->
                    prefs.edit().putString("iconPack",id).apply()
                    iconPack=null;loadedIconPackId="";iconCache.evictAll()
                    markCatalogDirty();refresh()
                }
            }
        }
    }
    private fun selectDock(){
        if(workspace.locked)return
        val entries=workspace.snapshot().filter{workspace.visible(it)&&it.kind!=Kind.FOLDER&&!workspace.isArchived(it.id)}.sortedBy{label(it).lowercase(java.util.Locale.ROOT)}
        iconDialogs.dock(entries.map{it.id},entries.map(::label),dockIds()){wanted->
            if(!workspace.locked){
                val ordered=DockSelection.ordered(dockIds(),wanted)
                prefs.edit().putString("dockIds",JSONArray(ordered).toString()).putString("dockMode","MANUAL").apply()
            }
        }
    }
    private fun choosePercent(){
        val values=intArrayOf(0,15,30,50,70,85,100)
        AlertDialog.Builder(this).setSingleChoiceItems(values.map{"$it%"}.toTypedArray(),values.indexOf(prefs.getInt("wallpaperDim",50))){d,i->
            prefs.edit().putInt("wallpaperDim",values[i]).apply();d.dismiss()
        }.show()
    }
    private fun backupMenu(){
        backupDialogs.mainMenu{action->
            when(action){
                BackupMenuAction.EXPORT->pickDocument(true,810,"application/json","dp-launcher-backup.json")
                BackupMenuAction.IMPORT->if(!workspace.locked)pickDocument(false,811,"*/*","")else documentMessage(R.string.backup_locked)
                BackupMenuAction.INVENTORY_EXPORT->backupDialogs.inventoryFormat{format->
                    pendingFormat=format;pickDocument(true,812,format.mime,"dp-launcher-apps."+format.extension)
                }
                BackupMenuAction.INVENTORY_IMPORT->pickDocument(false,813,"*/*","")
                BackupMenuAction.RECOVER->if(!workspace.locked)documentTask({documents.decode(documents.recoveryText())}){previewBackup(it)}else documentMessage(R.string.backup_locked)
                BackupMenuAction.ENCRYPT_EXPORT->pickDocument(true,814,"application/octet-stream","dp-launcher-backup.dpb")
                BackupMenuAction.SHARE->shareBackupDialog()
                BackupMenuAction.AUTO->autoBackupMenu()
                BackupMenuAction.LOCAL->localBackups()
                BackupMenuAction.EXTERNAL->externalBackups()
                BackupMenuAction.MEDIA_EXPORT->backupDialogs.confirmArchive(R.string.wallpaper_archive_export_notice){pickDocument(true,824,"application/zip","dp-wallpaper-media.zip")}
                BackupMenuAction.MEDIA_IMPORT->if(!workspace.locked)pickDocument(false,823,"application/zip","")else documentMessage(R.string.backup_locked)
                BackupMenuAction.LIBRARY_EXPORT->backupDialogs.confirmArchive(R.string.wallpaper_library_export_notice){pickDocument(true,825,"application/zip","dp-wallpaper-library.zip")}
                BackupMenuAction.LIBRARY_IMPORT->if(!workspace.locked)backupDialogs.confirmArchive(R.string.wallpaper_library_import_notice){
                    if(!workspace.locked)pickDocument(false,826,"application/zip","")
                }else documentMessage(R.string.backup_locked)
            }
        }
    }
    private fun pickDocument(create:Boolean,code:Int,mime:String,name:String){
        if(documentBusy)return
        runCatching{startActivityForResult(DocumentPickerIntent.document(create,mime,name),code)}.onFailure{documentMessage(R.string.backup_failed)}
    }
    override fun onSaveInstanceState(outState:Bundle){
        if(searching&&!startedExternal){
            outState.putBoolean("searchOpen",true)
            outState.putString("searchQuery",searchField?.text?.toString()?.take(4096).orEmpty())
            outState.putInt("searchSelectionStart",searchField?.selectionStart ?: -1)
            outState.putInt("searchSelectionEnd",searchField?.selectionEnd ?: -1)
        }
        outState.putString("inventoryFormat",pendingFormat.name)
        outState.putString("pendingScriptImageId",pendingScriptImageId)
        outState.putInt("pendingWidgetId",widgetShelf.restorablePendingId())
        outState.putInt("pendingWidgetSequence",widgetShelf.restorablePendingSequence() ?: -1)
        outState.putBoolean("setupPending",setupPending)
        super.onSaveInstanceState(outState)
    }
    @Deprecated("Native SAF activity result")
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?){
        super.onActivityResult(requestCode,resultCode,data)
        if(requestCode==SetupActivity.REQUEST){setupPending=false;recreate();return}
        if(WidgetShelf.isWidgetRequest(requestCode)){
            widgetResult(requestCode,resultCode,data);return
        }
        if(requestCode==825||requestCode==826){
            if(resultCode==RESULT_OK&&!loadFailed)data?.data?.let{uri->
                if(requestCode==825)documentTask({WallpaperLibraryArchive(applicationContext).export(uri)}){documentMessage(R.string.backup_saved)}
                else if(!workspace.locked)documentTask({WallpaperLibraryArchive(applicationContext).importFrom(uri)}){imported->
                    Toast.makeText(this,getString(R.string.wallpaper_library_imported,imported.scripts.size,imported.videos.size),Toast.LENGTH_LONG).show()
                }
            }
            return
        }
        if(requestCode==824||requestCode==823){
            if(resultCode==RESULT_OK&&!loadFailed)data?.data?.let{uri->
                if(requestCode==824)documentTask({WallpaperMediaArchive(this).export(uri)}){documentMessage(R.string.backup_saved)}
                else if(!workspace.locked)importWallpaperArchive(uri)
            }
            return
        }
        if(requestCode in 818..821){
            val scriptId=pendingScriptImageId;pendingScriptImageId=null
            if(resultCode==RESULT_OK&&!loadFailed&&!workspace.locked)data?.data?.let{importDslImage(requestCode-817,it,scriptId)}
            return
        }
        if(requestCode==817){
            if(resultCode==RESULT_OK&&!loadFailed&&!workspace.locked)data?.data?.let(::prepareVideo)
            return
        }
        if(requestCode==816){
            if(resultCode==RESULT_OK&&!loadFailed&&!workspace.locked)data?.data?.let(::prepareGif)
            return
        }
        if(requestCode !in 810..815||resultCode!=RESULT_OK||loadFailed)return
        val uri=data?.data ?: return
        when(requestCode){
            810->{
                val raw=documents.encode(workspace,prefs)
                documentTask({documents.write(uri,raw)}){documentMessage(R.string.backup_saved)}
            }
            811->if(!workspace.locked)documentTask({documents.read(uri)}){readBackup(it)}
            812->{
                val snapshot=catalog.filterKeys{!ProfileIdentity.secondary(it)}.values.mapNotNull{it.firstOrNull()}
                val format=pendingFormat
                documentTask({
                    require(snapshot.isNotEmpty())
                    val items=snapshot.map{a->
                        val pkg=a.componentName.packageName
                        val installer=PlatformPackage.installer(packageManager,pkg)
                        val installerLabel=if(installer.isEmpty())"" else runCatching{packageManager.getApplicationLabel(packageManager.getApplicationInfo(installer,0)).toString()}.getOrDefault("")
                        InventoryItem(pkg,a.label.toString(),installer,installerLabel)
                    }
                    documents.write(uri,InventoryCodec.encode(items,format))
                }){documentMessage(R.string.backup_saved)}
            }
            813->documentTask({InventoryCodec.decode(documents.read(uri))}){previewInventory(it)}
            815->{
                val flags=(data.flags and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION))
                runCatching{
                    require(flags==(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION))
                    contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                    val old=autoPrefs.getString("tree",null)
                    try{check(autoPrefs.edit().putString("tree",uri.toString()).commit())}
                    catch(e:Exception){
                        if(old!=uri.toString())runCatching{contentResolver.releasePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)}
                        throw e
                    }
                    if(old!=null&&old!=uri.toString())runCatching{contentResolver.releasePersistableUriPermission(Uri.parse(old),Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)}
                    AutoBackup.changed(this)
                }.onFailure{documentMessage(R.string.backup_failed)}
                autoBackupMenu()
            }
            814->passwordDialog(true){password->
                val raw=documents.encode(workspace,prefs)
                documentTask({try{val m=BackupCrypto.newMaterial(password);try{documents.write(uri,BackupCrypto.encrypt(raw,m))}finally{m.key.fill(0)}}finally{password.fill(0.toChar())}}){documentMessage(R.string.backup_saved)}
            }
        }
    }
    private val backupDialogs by lazy{BackupDialogs(this,::documentMessage)}
    private fun passwordDialog(confirm:Boolean,action:(CharArray)->Unit)=backupDialogs.password(confirm,action)
    private fun readBackup(raw:String){
        if(BackupCrypto.encrypted(raw))passwordDialog(false){pass->
            documentTask({try{documents.decode(BackupCrypto.decrypt(raw,pass))}finally{pass.fill(0.toChar())}}){previewBackup(it)}
        }else documentTask({documents.decode(raw)}){previewBackup(it)}
    }
    private fun shareBackupDialog(){
        backupDialogs.shareChoice{encrypted->
            val raw=documents.encode(workspace,prefs)
            if(!encrypted)documentTask({BackupShareProvider.create(this,raw,false)}){shareUri(it,false)}
            else passwordDialog(true){pass->
                documentTask({try{val m=BackupCrypto.newMaterial(pass);try{BackupShareProvider.create(this,BackupCrypto.encrypt(raw,m),true)}finally{m.key.fill(0)}}finally{pass.fill(0.toChar())}}){shareUri(it,true)}
            }
        }
    }
    private fun shareUri(uri:Uri,encrypted:Boolean)=backupDialogs.share(uri,encrypted)
    private fun autoBackupMenu(){
        val p=autoPrefs
        val options=backupDialogs.autoOptions(p)
        AlertDialog.Builder(this).setTitle(R.string.backup_auto).setItems(options){_,i->
            when(i){
                0,1->{
                    val key=if(i==0)"periodic" else "changes"
                    p.edit().putBoolean(key,!p.getBoolean(key,false)).commit()
                    runCatching{AutoBackup.schedule(this);AutoBackup.changed(this)}.onFailure{documentMessage(R.string.backup_failed)}
                    autoBackupMenu()
                }
                2,3->{
                    val key=if(i==2)"days" else "retention"
                    backupDialogs.autoDays{days->
                        p.edit().putInt(key,days).commit()
                        runCatching{AutoBackup.schedule(this);AutoBackup.changed(this)}.onFailure{documentMessage(R.string.backup_failed)}
                        autoBackupMenu()
                    }
                }
                4->if(p.getBoolean("encrypted",false)){
                    AlertDialog.Builder(this).setMessage(R.string.backup_disable_encryption).setPositiveButton(android.R.string.ok){_,_->if(p.edit().putBoolean("encrypted",false).commit())AutoBackup.changed(this) else documentMessage(R.string.backup_failed);autoBackupMenu()}.setNegativeButton(android.R.string.cancel,null).show()
                }else passwordDialog(true){pass->
                    documentTask({try{BackupKey(this).configure(pass);check(p.edit().putBoolean("encrypted",true).commit())}finally{pass.fill(0.toChar())}}){AutoBackup.changed(this);autoBackupMenu()}
                }
                6->AlertDialog.Builder(this).setItems(arrayOf(getString(R.string.backup_external),getString(R.string.backup_local))){_,n->
                    if(n==0){
                        val intent=DocumentPickerIntent.tree()
                        runCatching{startActivityForResult(intent,815)}.onFailure{documentMessage(R.string.backup_failed)}
                    }else{
                        val old=p.getString("tree",null)
                        p.edit().remove("tree").commit()
                        if(old!=null)runCatching{contentResolver.releasePersistableUriPermission(Uri.parse(old),Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)}
                        AutoBackup.changed(this);autoBackupMenu()
                    }
                }.show()
                7->{
                    val enabled=!p.getBoolean("notifyErrors",false)
                    p.edit().putBoolean("notifyErrors",enabled).apply()
                    if(enabled&&Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)
                        requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),816)
                    autoBackupMenu()
                }
                8->passwordDialog(true){pass->
                    documentTask({try{BackupKey(this).configure(pass);check(p.edit().putBoolean("encrypted",true).commit())}finally{pass.fill(0.toChar())}}){AutoBackup.changed(this);autoBackupMenu()}
                }
                9->backupNow()
            }
        }.show()
    }
    private fun backupNow(){
        if(!ready){documentMessage(R.string.backup_failed);return}
        val p=autoPrefs
        val destination=getString(if(p.contains("tree"))R.string.backup_external else R.string.backup_local)
        val protection=getString(if(p.getBoolean("encrypted",false))R.string.backup_protected else R.string.backup_unprotected)
        backupDialogs.confirmBackupNow(destination,protection,p.getInt("retention",7).coerceIn(1,30)){
            documentTask({check(AutoBackup.run(applicationContext,AutoBackup.MANUAL){Thread.currentThread().isInterrupted})}){
                documentMessage(R.string.backup_saved);autoBackupMenu()
            }
        }
    }
    private fun externalBackups(){
        val selected=autoPrefs.getString("tree",null)
        if(selected==null){documentMessage(R.string.backup_no_external);return}
        val target=SafBackupTarget(this,Uri.parse(selected))
        documentTask({target.copies()}){copies->
            backupDialogs.externalCopies(copies){copy,share->
                if(!share&&workspace.locked){documentMessage(R.string.backup_locked);return@externalCopies}
                if(!share)documentTask({
                    check(autoPrefs.getString("tree",null)==selected)
                    target.read(copy)
                }){readBackup(it)}
                else documentTask({
                    check(autoPrefs.getString("tree",null)==selected)
                    val raw=target.read(copy)
                    BackupShareProvider.create(this,raw,copy.encrypted)
                }){shareUri(it,copy.encrypted)}
            }
        }
    }
    private fun localBackups(){
        backupDialogs.localCopies(AutoBackup.copies(this)){file,share->
            if(!share){
                if(!workspace.locked)documentTask({AutoBackup.readCopy(this,file)}){readBackup(it)}
                else documentMessage(R.string.backup_locked)
            }else documentTask({BackupShareProvider.create(this,AutoBackup.readCopy(this,file),file.extension=="dpb")}){shareUri(it,file.extension=="dpb")}
        }
    }
    private fun documentMessage(res:Int){Toast.makeText(this,res,Toast.LENGTH_LONG).show()}
    private fun <T> documentTask(task:()->T,done:(T)->Unit){
        if(documentBusy)return
        documentBusy=true
        documentWorker.execute{
            val result=runCatching(task)
            runOnUiThread{
                documentBusy=false
                if(isDestroyed||isFinishing)return@runOnUiThread
                result.onSuccess(done).onFailure{documentMessage(R.string.backup_failed)}
            }
        }
    }
    private fun previewInventory(items:List<InventoryItem>){
        backupDialogs.inventory(BackupPreview.inventory(items,catalog.keys))
    }
    private fun previewBackup(decoded:BackupDocuments.Decoded){
        if(workspace.locked||!ready){documentMessage(R.string.backup_locked);return}
        val incoming=decoded.workspace
        backupDialogs.confirmRestore(BackupPreview.restore(incoming.snapshot(),catalog.keys)){
                if(workspace.locked)return@confirmRestore
                val wasLight=lightUi()
                val oldPack=selectedIconPack()
                val oldOverrides=overrideRaw()
                try{
                    incoming.visibleProfileApps=workspace.visibleProfileApps
                    require(incoming.reconcile(catalogMetadata,authoritativeScopes=scanScopes,preserveIds=temporarilyUnavailable))
                    // Preserve source-only legacy scripts before a portable restore replaces them.
                    if(prefs.getString("dpWallpaperDsl",null)!=decoded.settings["dpWallpaperDsl"]){
                        WallpaperLibrary(this).captureActiveScript()
                    }
                    restoreJournal.replace(workspace,incoming,decoded.settings,prefs)
                    pinnedIconCache.evictAll();workspace=incoming;currentFolder=Workspace.ROOT
                    runCatching{AutoBackup.changed(this)}
                    documentMessage(R.string.backup_saved)
                    if(wasLight!=lightUi())recreate() else {
                        if(oldPack!=selectedIconPack()||oldOverrides!=overrideRaw()){
                            iconPack=null;loadedIconPackId="";individualIcons=emptyMap();individualPacks=emptyMap()
                            iconCache.evictAll();markCatalogDirty();refresh()
                        }
                        applyOrientation();render()
                    }
                }catch(e:Exception){
                    documentMessage(R.string.backup_failed)
                    // The next activity must recover the undo log before enabling edits.
                    if(restoreJournal.hasPending())recreate()
                }
        }
    }
    private fun chooseSize(key:String,values:IntArray,current:Int,affectsCapacity:Boolean){
        if(workspace.locked)return
        AlertDialog.Builder(this).setSingleChoiceItems(values.map{"$it dp"}.toTypedArray(),values.indexOf(current)){d,i->
            val value=values[i]
            if(affectsCapacity&&fixedRequested()&&!workspace.fitsRoot(orientation(),geometry(value).second)){
                Toast.makeText(this,R.string.fixed_overflow,Toast.LENGTH_SHORT).show()
            }else{
                prefs.edit().putInt(key,value).apply()
                if(key in setOf("edgeLeft","edgeRight")&&fixedRequested()&&!workspace.fitsRoot(orientation(),geometry().second)){
                    prefs.edit().putInt(key,current).apply();documentMessage(R.string.fixed_overflow)
                }
            }
            d.dismiss()
        }.show()
    }
    private fun wallpaper(){
        val options=arrayOf(getString(R.string.wallpaper_system),getString(R.string.wallpaper_dp),getString(R.string.wallpaper_solid),getString(R.string.wallpaper_gif),getString(R.string.wallpaper_video))
        AlertDialog.Builder(this).setTitle(R.string.wallpaper).setItems(options){_,i->
            if(i==0)runCatching{startActivity(Intent(Intent.ACTION_SET_WALLPAPER))}.onFailure{documentMessage(R.string.wallpaper_unavailable)}
            else if(i==1)dpWallpaperMenu() else if(i==2)solidWallpaperMenu() else if(i==3)gifWallpaperMenu() else videoWallpaperMenu()
        }.setNegativeButton(android.R.string.cancel,null).show()
    }
    private fun videoWallpaperMenu(){
        wallpaperSettingsDialogs.video{action->
            if(workspace.locked){documentMessage(R.string.backup_locked);return@video}
            if(documentBusy)return@video
            when(action){
                VideoWallpaperAction.CHOOSE->VideoConversionSettings.choose(this){_,_->
                    if(!workspace.locked&&!documentBusy)pickDocument(false,817,"video/*","")
                }
                VideoWallpaperAction.SYSTEM->systemVideoWallpaper()
                VideoWallpaperAction.TINT->chooseVideoTint()
                VideoWallpaperAction.LIBRARY->savedVideoMenu()
                VideoWallpaperAction.DISABLE->{
                    prefs.edit().remove(VideoWallpaperStore.KEY).apply()
                    if(!settings&&!searching)render()
                }
            }
        }
    }
    private fun savedVideoMenu(){
        if(workspace.locked||documentBusy)return
        val library=WallpaperLibrary(this)
        val ids=runCatching{library.videos()}.getOrElse{documentMessage(R.string.backup_failed);return}
        val active=VideoWallpaperStore.selected(this)
        val rows=ids.map{id->SavedVideoRow(id,library.videoName(id),
            android.text.format.Formatter.formatFileSize(this,VideoWallpaperStore.file(this,id).length()),id==active)}
        val summary=getString(R.string.wallpaper_library_storage,ids.size,android.text.format.Formatter.formatFileSize(this,library.videoBytes(ids)))
        fun available()=!workspace.locked&&!documentBusy&&!isDestroyed&&!isFinishing
        fun stillExists(id:String):Boolean{
            if(!available())return false
            if(VideoWallpaperStore.file(this,id).isFile)return true
            documentMessage(R.string.backup_failed);return false
        }
        wallpaperMediaDialogs.savedVideos(rows,summary,::available,{row,action->
            val id=row.id
            if(!stillExists(id))return@savedVideos
            when(action){
                SavedVideoAction.APPLY->previewConvertedVideo(id)
                SavedVideoAction.RENAME->wallpaperLibraryName(library.videoName(id)){name->
                    if(stillExists(id)){check(library.renameVideo(id,name));savedVideoMenu()}
                }
                SavedVideoAction.REPREPARE->VideoConversionSettings.choose(this){_,_->
                    if(stillExists(id))prepareVideo(Uri.fromFile(VideoWallpaperStore.file(this,id)))
                }
                SavedVideoAction.DELETE->wallpaperMediaDialogs.confirmVideoDelete(library.videoName(id),::available){
                    if(!stillExists(id))return@confirmVideoDelete
                    if(runCatching{WallpaperImportJournal(this).pending()!=null}.getOrDefault(true)){
                        documentMessage(R.string.backup_failed);return@confirmVideoDelete
                    }
                    if(VideoWallpaperStore.selected(this)==id&&!prefs.edit().remove(VideoWallpaperStore.KEY).commit()){
                        documentMessage(R.string.backup_failed);return@confirmVideoDelete
                    }
                    VideoWallpaperStore.delete(this,id)
                    if(VideoWallpaperStore.file(this,id).exists())documentMessage(R.string.backup_failed)
                    else library.forgetVideo(id)
                    if(!settings&&!searching)render()
                    savedVideoMenu()
                }
            }
        },{
            wallpaperMediaDialogs.videoSort(library.videoSort,::available){mode->
                if(available()){
                    runCatching{library.videoSort=mode}.onFailure{documentMessage(R.string.backup_failed)}
                    savedVideoMenu()
                }
            }
        },{
            if(available())VideoConversionSettings.choose(this){_,_->
                if(available())pickDocument(false,817,"video/*","")
            }
        })
    }
    private val wallpaperDialogs by lazy{WallpaperDialogs(this,{workspace.locked},::dp,::documentMessage)}
    private val wallpaperSettingsDialogs by lazy{WallpaperSettingsDialogs(this)}
    private val wallpaperScriptDialogs by lazy{WallpaperScriptDialogs(this,{workspace.locked},{documentBusy},::dp,::text,wallpaperDialogs)}
    private val wallpaperMediaDialogs by lazy{WallpaperMediaDialogs(this,prefs,{workspace.locked},::dp,::documentMessage){if(!settings&&!searching)render()}}
    private fun wallpaperLibraryName(initial:String,save:(String)->Unit)=wallpaperDialogs.wallpaperLibraryName(initial,save)
    private fun chooseVideoTint()=wallpaperMediaDialogs.chooseVideoTint()
    private fun systemVideoWallpaper()=wallpaperMediaDialogs.systemVideoWallpaper()
    private fun prepareVideo(uri:Uri){
        if(documentBusy||workspace.locked)return
        documentBusy=true
        val (options,size)=VideoConversionSettings.saved(this)
        val session=VideoConversion(this,options,size){id->
            videoConversion=null;documentBusy=false
            if(id!=null){
                // Preparation succeeded: keep the file even when the preview is cancelled.
                if(!isDestroyed&&!isFinishing&&!workspace.locked)previewConvertedVideo(id)
            }
        }
        videoConversion=session
        session.start(uri)
    }
    private fun previewConvertedVideo(id:String)=wallpaperMediaDialogs.previewConvertedVideo(id)
    private fun gifWallpaperMenu(){
        wallpaperSettingsDialogs.gif{action->
            if(workspace.locked){documentMessage(R.string.backup_locked);return@gif}
            if(documentBusy)return@gif
            when(action){
                GifWallpaperAction.CHOOSE->pickDocument(false,816,"image/gif","")
                GifWallpaperAction.REMOVE->{
                    prefs.edit().remove(GifWallpaperStore.KEY).apply()
                    GifWallpaperStore.prune(this,null)
                    if(!settings&&!searching)render()
                }
            }
        }
    }
    private fun prepareGif(uri:Uri){
        if(documentBusy)return
        documentBusy=true
        documentWorker.execute{
            val result=runCatching{
                val bytes=(contentResolver.openInputStream(uri) ?: error("Cannot open GIF")).use(GifPolicy::read)
                bytes to GifFrame.decode(bytes)
            }
            runOnUiThread{
                documentBusy=false
                if(isDestroyed||isFinishing)return@runOnUiThread
                result.onFailure{documentMessage(R.string.wallpaper_gif_invalid)}.onSuccess{(bytes,frame)->
                    wallpaperMediaDialogs.previewGif(frame){saveGif(bytes)}
                }
            }
        }
    }
    private fun saveGif(bytes:ByteArray){
        if(documentBusy)return
        documentBusy=true
        documentWorker.execute{
            val result=runCatching{GifWallpaperStore.save(this,bytes)}
            runOnUiThread{
                documentBusy=false
                if(isDestroyed||isFinishing){result.getOrNull()?.let{GifWallpaperStore.prune(this,GifWallpaperStore.selected(this))};return@runOnUiThread}
                result.onFailure{documentMessage(R.string.wallpaper_gif_invalid)}.onSuccess{id->
                    if(workspace.locked){GifWallpaperStore.prune(this,GifWallpaperStore.selected(this));documentMessage(R.string.backup_locked)}
                    else{
                        prefs.edit().putString(GifWallpaperStore.KEY,id).remove(VideoWallpaperStore.KEY).remove("dpWallpaperSolid").putBoolean("dpWallpaperInside",true).apply()
                        GifWallpaperStore.prune(this,id)
                        if(!settings&&!searching)render()
                    }
                }
            }
        }
    }
    private fun solidWallpaperMenu(){
        val current=DpWallpaperSettings.solid(this)
        wallpaperSettingsDialogs.solid(current){action->
            if(workspace.locked){documentMessage(R.string.backup_locked);return@solid}
            when(action){
                SolidWallpaperAction.RESET->{
                    prefs.edit().remove("dpWallpaperSolid").apply()
                    if(!settings&&!searching)render()
                }
                SolidWallpaperAction.STANDARD,SolidWallpaperAction.CUSTOM->
                    wallpaperSettingsDialogs.solidColor(current,action==SolidWallpaperAction.CUSTOM){color->
                        if(workspace.locked)documentMessage(R.string.backup_locked)
                        else{
                            prefs.edit().putString("dpWallpaperSolid",SolidWallpaper.format(color)).remove(VideoWallpaperStore.KEY).remove(GifWallpaperStore.KEY).putBoolean("dpWallpaperInside",true).apply()
                            if(!settings&&!searching)render()
                        }
                    }
            }
        }
    }
    private fun dpWallpaperMenu(){
        val config=DpWallpaperSettings.read(this)
        wallpaperSettingsDialogs.procedural(config,prefs.getBoolean("dpWallpaperInside",false),DpWallpaperSettings.scene(this)!=null){action->
            when(action){
                WallpaperAction.INTERNAL->{
                    if(workspace.locked){documentMessage(R.string.backup_locked);return@procedural}
                    prefs.edit().putBoolean("dpWallpaperInside",!prefs.getBoolean("dpWallpaperInside",false)).apply()
                    if(!settings&&!searching)render()
                    dpWallpaperMenu()
                }
                WallpaperAction.SYSTEM_LIVE->{
                    val intent=Intent(android.app.WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
                        .putExtra(android.app.WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,android.content.ComponentName(this,DpWallpaperService::class.java))
                    runCatching{startActivity(intent)}.onFailure{documentMessage(R.string.wallpaper_unavailable)}
                }
                WallpaperAction.PREVIEW->wallpaperSettingsDialogs.preview(wallpaperPreview())
                WallpaperAction.PRESET->wallpaperSettingsDialogs.preset(config.preset){preset->
                    if(workspace.locked||documentBusy)return@preset
                    if(runCatching{WallpaperLibrary(this).captureActiveScript()}.isFailure){documentMessage(R.string.backup_failed);return@preset}
                    val editor=prefs.edit().putString("dpWallpaperPreset",preset.name).putBoolean("dpWallpaperInside",true).remove(GifWallpaperStore.KEY).remove("dpWallpaperSolid").remove("dpWallpaperDsl").remove(WallpaperLibrary.ACTIVE_SCRIPT)
                    if(preset==WallpaperPreset.MATRIX_DATA)editor.putBoolean(WallpaperLiveData.CLOCK,true).putBoolean(WallpaperLiveData.BATTERY,true)
                    // Scripted presets can be composed over video.
                    if(preset.script==null)editor.remove(VideoWallpaperStore.KEY)
                    editor.apply();if(!settings&&!searching)render()
                    if(preset==WallpaperPreset.MATRIX_DATA&&!prefs.getBoolean(WallpaperNotificationData.KEY,false))wallpaperDataMenu() else dpWallpaperMenu()
                }
                WallpaperAction.PALETTE->wallpaperSettingsDialogs.palette(config.palette){palette->
                    if(workspace.locked)return@palette
                    prefs.edit().putString("dpWallpaperPalette",palette.name).apply();dpWallpaperMenu()
                }
                WallpaperAction.FPS->wallpaperNumber(WallpaperNumberSetting.FPS,config)
                WallpaperAction.SPEED->wallpaperNumber(WallpaperNumberSetting.SPEED,config)
                WallpaperAction.INTENSITY->wallpaperNumber(WallpaperNumberSetting.INTENSITY,config)
                WallpaperAction.STATIC->{
                    if(workspace.locked)return@procedural
                    prefs.edit().putBoolean("dpWallpaperStill",!config.still).apply();dpWallpaperMenu()
                }
                WallpaperAction.DSL->editWallpaperDsl()
                WallpaperAction.RESET_DSL->{
                    if(workspace.locked||documentBusy)return@procedural
                    if(runCatching{WallpaperLibrary(this).captureActiveScript()}.isFailure){documentMessage(R.string.backup_failed);return@procedural}
                    prefs.edit().remove("dpWallpaperDsl").remove(WallpaperLibrary.ACTIVE_SCRIPT).apply{if(config.preset==WallpaperPreset.MATRIX_DATA)putString("dpWallpaperPreset",WallpaperPreset.MATRIX.name)}.apply()
                    if(!settings&&!searching)render();dpWallpaperMenu()
                }
                WallpaperAction.SOLID->solidWallpaperMenu()
                WallpaperAction.GIF->gifWallpaperMenu()
                WallpaperAction.VIDEO->videoWallpaperMenu()
                WallpaperAction.IMAGES->dslImagesMenu()
                WallpaperAction.DATA->wallpaperDataMenu()
                WallpaperAction.HELP->wallpaperDslHelp()
                WallpaperAction.SCRIPTS->savedScriptMenu()
                WallpaperAction.LIBRARY->wallpaperLibraryManager()
            }
        }
    }
    private fun importWallpaperArchive(uri:Uri){
        if(documentBusy||workspace.locked)return
        documentBusy=true
        val archive=WallpaperMediaArchive(applicationContext)
        documentWorker.execute{
            val result=runCatching{archive.stage(uri)}
            runOnUiThread{
                if(isDestroyed||isFinishing||workspace.locked){
                    result.getOrNull()?.let{archive.discard(it)};documentBusy=false;return@runOnUiThread
                }
                result.onFailure{documentBusy=false;documentMessage(R.string.backup_failed)}.onSuccess{staged->
                    var accepted=false
                    var attempted=false
                    val media=if(staged.gif!=null)"GIF" else if(staged.video!=null)"MP4" else "—"
                    val dialog=AlertDialog.Builder(this).setTitle(R.string.wallpaper_archive_import)
                        .setMessage(getString(R.string.wallpaper_archive_summary,staged.slots,media))
                        .setNegativeButton(android.R.string.cancel,null).setPositiveButton(android.R.string.ok){_,_->
                            if(!workspace.locked){
                                attempted=true
                                accepted=runCatching{archive.apply(staged)}.getOrDefault(false)
                                documentMessage(if(accepted)R.string.backup_saved else R.string.backup_failed)
                                if(accepted){runCatching{AutoBackup.changed(this)};if(!settings&&!searching)render()}
                            }
                        }.create()
                    dialog.setOnDismissListener{
                        // On uncertain persistent commit failure retain staged files for recovery.
                        if(!accepted&&!attempted)archive.discard(staged)
                        documentBusy=false
                    }
                    dialog.show()
                }
            }
        }
    }
    private fun dslImagesMenu(scriptId:String?=null){
        if(workspace.locked||documentBusy)return
        val library=WallpaperLibrary(this)
        val target=runCatching{scriptId ?: library.captureActiveScript()?.id}.getOrElse{documentMessage(R.string.backup_failed);return}
        val generation=runCatching{target?.let{library.ensureImages(it)} ?: DslImageStore.generation(this)}.getOrElse{documentMessage(R.string.backup_failed);return}
        val title=library.scripts().firstOrNull{it.id==target}?.name?.let{getString(R.string.wallpaper_dsl_images)+" · "+it} ?: getString(R.string.wallpaper_dsl_images)
        wallpaperScriptDialogs.images(title,{slot->DslImageStore.file(this,slot,generation).baseFile.exists()}){slot,action->
            if(workspace.locked){documentMessage(R.string.backup_locked);return@images}
            if(documentBusy)return@images
            when(action){
                ScriptImageAction.IMPORT->{
                    val request=ScriptLibraryChoices.imageRequest(slot) ?: return@images
                    pendingScriptImageId=target;pickDocument(false,request,"image/*","")
                }
                ScriptImageAction.REMOVE->{
                    DslImageStore.remove(this,slot,generation);DslImageStore.notifyChanged(this)
                    dslImagesMenu(target)
                }
            }
        }
    }
    private fun importDslImage(slot:Int,uri:Uri,scriptId:String?){
        if(documentBusy||workspace.locked)return
        documentBusy=true
        documentWorker.execute{
            val result=runCatching{
                val bytes=(contentResolver.openInputStream(uri) ?: error("Cannot open image")).use(DslImageStore::read)
                synchronized(WallpaperLibrary.LOCK){
                    val generation=scriptId?.let{WallpaperLibrary(this).ensureImages(it)} ?: DslImageStore.generation(this)
                    DslImageStore.save(this,slot,bytes,generation)
                }
            }
            runOnUiThread{
                documentBusy=false
                if(result.isSuccess)DslImageStore.notifyChanged(this)
                if(isDestroyed||isFinishing)return@runOnUiThread
                if(result.isSuccess)dslImagesMenu(scriptId) else documentMessage(R.string.wallpaper_image_invalid)
            }
        }
    }
    private fun wallpaperDataMenu(){
        if(workspace.locked){documentMessage(R.string.backup_locked);return}
        wallpaperScriptDialogs.dataSources({prefs.getBoolean(it.key,false)}){checked->
            if(workspace.locked)return@dataSources
            val editor=prefs.edit()
            checked.forEach{(source,on)->editor.putBoolean(source.key,on)}
            editor.apply()
            val notifications=checked[WallpaperDataSource.NOTIFICATIONS]==true
            if(!notifications)WallpaperNotificationData.replace(null)
            if(notifications&&!NotificationBadges.allowed(this)){
                wallpaperScriptDialogs.notificationNotice{
                    runCatching{startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))}
                }
            }
            if(!settings&&!searching)render()
        }
    }
    private fun wallpaperDslHelp()=wallpaperDialogs.wallpaperDslHelp()
    private fun wallpaperPreview(scene:WallpaperScene?=null,scriptId:String?=null):FrameLayout=
        wallpaperDialogs.wallpaperPreview(scene,scriptId)
    private fun wallpaperLibraryManager(){
        if(workspace.locked||documentBusy)return
        val library=WallpaperLibrary(this)
        val stats=runCatching{library.captureActiveScript();library.scripts().size to library.videos()}.getOrElse{documentMessage(R.string.backup_failed);return}
        val scriptCount=stats.first;val videos=stats.second
        val active=library.activeScript()?.name ?: "—"
        val currentVideo=VideoWallpaperStore.selected(this)?.let{library.videoName(it)} ?: "—"
        val summary=getString(R.string.wallpaper_library_manager_summary,active,currentVideo,
            scriptCount,videos.size,android.text.format.Formatter.formatFileSize(this,library.videoBytes(videos)))
        wallpaperScriptDialogs.manager(summary,::savedScriptMenu,::savedVideoMenu,{wallpaperPreview()},
            {pickDocument(true,825,"application/zip","dp-wallpaper-library.zip")},
            {pickDocument(false,826,"application/zip","")})
    }
    private fun savedScriptMenu(){
        if(workspace.locked||documentBusy)return
        val library=WallpaperLibrary(this)
        val scripts=runCatching{library.captureActiveScript();library.scripts()}.getOrElse{documentMessage(R.string.backup_failed);return}
        val active=library.activeScript()?.id
        val byId=scripts.associateBy{it.id}
        wallpaperScriptDialogs.savedScripts(scripts,active,{id->
            library.ensureImages(id)
            WallpaperScriptThumbnails.render(applicationContext,byId.getValue(id))
        },{script,action->
            if(workspace.locked||documentBusy)return@savedScripts
            when(action){
                SavedScriptAction.APPLY->if(applySavedScript(script))savedScriptMenu()
                SavedScriptAction.EDIT->editWallpaperDsl(script)
                SavedScriptAction.IMAGES->dslImagesMenu(script.id)
                SavedScriptAction.PREVIEW->{
                    if(runCatching{library.ensureImages(script.id)}.isFailure){documentMessage(R.string.backup_failed);return@savedScripts}
                    val scene=runCatching{WallpaperDsl.parse(script.source)}.getOrElse{documentMessage(R.string.wallpaper_dsl_invalid);return@savedScripts}
                    wallpaperScriptDialogs.savedPreview(script.name,wallpaperPreview(scene,script.id)){
                        if(!workspace.locked&&!documentBusy&&applySavedScript(script))savedScriptMenu()
                    }
                }
                SavedScriptAction.DUPLICATE->wallpaperLibraryName(script.name+" "+getString(R.string.wallpaper_library_copy_suffix)){name->
                    if(!workspace.locked&&!documentBusy){library.duplicateScript(script.id,name);savedScriptMenu()}
                }
                SavedScriptAction.DELETE->wallpaperScriptDialogs.confirmDelete(script.name){
                    if(workspace.locked||documentBusy)return@confirmDelete
                    if(!library.deactivate(script.id)){documentMessage(R.string.backup_failed);return@confirmDelete}
                    if(!library.deleteScript(script.id))documentMessage(R.string.backup_failed)
                    if(!settings&&!searching)render()
                    savedScriptMenu()
                }
            }
        },::wallpaperLibraryManager,{editWallpaperDsl(newScript=true)})
    }
    private fun applySavedScript(script:WallpaperLibrary.Script):Boolean{
        val ok=runCatching{
            val library=WallpaperLibrary(this)
            library.captureActiveScript()
            library.activate(script)
        }.getOrDefault(false)
        if(!ok)documentMessage(R.string.backup_failed) else if(!settings&&!searching)render()
        return ok
    }
    private fun editWallpaperDsl(saved:WallpaperLibrary.Script?=null,newScript:Boolean=false){
        if(workspace.locked)return
        val library=WallpaperLibrary(this)
        val previous=runCatching{library.captureActiveScript()}.getOrElse{documentMessage(R.string.backup_failed);return}
        val selected=saved ?: if(newScript)null else previous
        wallpaperScriptDialogs.editor(
            selected?.name ?: getString(R.string.wallpaper_library_new),
            WallpaperScriptDraft.initialSource(selected?.source,DpWallpaperSettings.read(this).preset),
            preview={scene->
                if(selected!=null&&runCatching{library.ensureImages(selected.id)}.isFailure){
                    documentMessage(R.string.backup_failed);null
                }else wallpaperPreview(scene,selected?.id ?: DslImageStore.newGeneration())
            },
            save={draft,apply->
                if(workspace.locked){documentMessage(R.string.backup_locked);false}
                else{
                    val wasActive=selected!=null&&library.activeScript()?.id==selected.id
                    val item=runCatching{library.saveScript(selected?.id,draft.title,draft.source)}.getOrElse{
                        documentMessage(R.string.backup_failed);null
                    }
                    if(item==null)false
                    else if(WallpaperScriptDraft.shouldActivate(apply,wasActive)){
                        if(!runCatching{library.activate(item)}.getOrDefault(false)){
                            documentMessage(R.string.backup_failed);false
                        }else{
                            if(!settings&&!searching)render()
                            true
                        }
                    }else true
                }
            },
            afterSaved=::savedScriptMenu)
    }
    private fun wallpaperNumber(setting:WallpaperNumberSetting,config:WallpaperConfig){
        wallpaperSettingsDialogs.number(setting,config){value->
            if(workspace.locked)return@number
            prefs.edit().putInt(setting.key,value).apply();dpWallpaperMenu()
        }
    }

    private val workspaceDialogs by lazy{WorkspaceDialogs(this,::text)}
    private fun nameDialog(initial:String="",action:(String)->Unit)=workspaceDialogs.name(initial,action)
    private fun emptyMenu(){
        val folderId=currentFolder
        val isRoot=folderId==Workspace.ROOT
        val canExtract=!isRoot&&!workspace.locked&&workspace.extractableApps(folderId).isNotEmpty()
        fun canEditFolder()=!isDestroyed&&!isFinishing&&!workspace.locked&&currentFolder==folderId&&workspace.get(folderId)?.kind==Kind.FOLDER
        workspaceDialogs.emptyMenu(isRoot,workspace.locked,canExtract,!isRoot){action->
            when(action){
                WorkspaceMenuAction.SETTINGS->showSettings()
                WorkspaceMenuAction.WALLPAPER->wallpaper()
                WorkspaceMenuAction.CREATE_FOLDER->if(currentFolder==Workspace.ROOT&&!workspace.locked)nameDialog{
                    if(currentFolder==Workspace.ROOT&&!workspace.locked&&mutate{workspace.createFolder(Workspace.newFolderId(),it,Workspace.ROOT,orientation(),capacityFor(Workspace.ROOT))})render()
                }
                WorkspaceMenuAction.EXTRACT->if(currentFolder!=Workspace.ROOT)extractFolderDialog(currentFolder)
                WorkspaceMenuAction.SORT->if(currentFolder==Workspace.ROOT)sortDesktopDialog()
                WorkspaceMenuAction.WIDGETS->if(currentFolder==Workspace.ROOT&&!workspace.locked)widgetMenu()
                WorkspaceMenuAction.OPEN_STYLE->if(canEditFolder()){
                    workspaceDialogs.openFolderStyle(workspace.get(folderId)?.openStyle ?: FolderOpenStyle.DEFAULT){style->
                        if(canEditFolder()&&mutate{workspace.setFolderOpenStyle(folderId,style)})render()
                    }
                }
                WorkspaceMenuAction.COMPACT->if(canEditFolder()){
                    if(mutate{workspace.compactFolder(folderId,orientation())})render()
                }
            }
        }
    }
    private fun categoryRootReservations():Map<Orientation,Set<Int>>{
        val o=orientation()
        val records=widgetShelf.records()
        val rootPanels=workspace.snapshot().filter{it.parent==Workspace.ROOT&&(it.portraitPanel!=null||it.landscapePanel!=null)}
        if(rootPanels.isEmpty()&&records.none{it.slot(Orientation.PORTRAIT)!=null||it.slot(Orientation.LANDSCAPE)!=null})return emptyMap()
        val (w,h)=workspaceArea(cellDp())
        val plan=widgetDesktop(w,h,cellDp(),widgetTiles(records,cellDp()))
        val other=if(o==Orientation.PORTRAIT)Orientation.LANDSCAPE else Orientation.PORTRAIT
        // We cannot measure the inactive grid exactly. Prevent new root folders
        // there while a widget has an anchor; reuse existing folders instead.
        return mapOf(o to (plan.grid.flatMap{it.slots(plan.metrics.columns)}+records.mapNotNull{it.slot(o)}+panelPlan(plan).reserved(plan.metrics.columns)).toSet(),
            other to if(records.any{it.slot(other)!=null}||rootPanels.any{it.panel(other)!=null})(0..Workspace.MAX_SLOT).toSet() else emptySet())
    }
    private fun sortLocale():java.util.Locale=resources.configuration.locales[0]
    private fun batchRootCapacity()=if(fixedRequested())geometry().second else Int.MAX_VALUE
    private fun sortDesktopDialog(){
        if(workspace.locked)return
        workspaceDialogs.sortMenu{byCategory->
            if(byCategory)workspaceDialogs.confirm(R.string.sort_by_category,getString(R.string.sort_category_confirm)) confirm@{
                if(!ready){documentMessage(R.string.sort_category_unavailable);return@confirm}
                if(mutate{workspace.sortByCategories(catalogMetadata,orientation(),batchRootCapacity(),categoryRootReservations(),sortLocale())}){
                    currentFolder=Workspace.ROOT;render()
                }else documentMessage(R.string.sort_category_no_changes)
            }else sortAlphabeticalDialog()
        }
    }
    private fun sortAlphabeticalDialog(){
        if(workspace.children(Workspace.ROOT,orientation()).none{it.kind==Kind.APP}){documentMessage(R.string.no_desktop_apps);return}
        workspaceDialogs.confirm(R.string.sort_desktop_apps,getString(R.string.sort_desktop_confirm)){
            if(mutate{workspace.sortDesktopApps(orientation(),batchRootCapacity(),sortLocale())}){
                currentFolder=Workspace.ROOT;render()
            }else documentMessage(R.string.batch_move_failed)
        }
    }
    private fun extractFolderDialog(id:String){
        if(workspace.locked)return
        val folder=workspace.get(id) ?: return
        val count=workspace.extractableApps(id).size
        if(count==0){documentMessage(R.string.no_folder_apps);return}
        workspaceDialogs.confirm(R.string.extract_folder_apps,getString(R.string.extract_folder_confirm,label(folder),count)){
            if(mutate{workspace.extractAppsToDesktop(id,orientation(),batchRootCapacity(),sortLocale())}){
                currentFolder=Workspace.ROOT;render()
            }else documentMessage(R.string.batch_move_failed)
        }
    }
    private fun rounded(color:Int, stroke:Int=0):GradientDrawable=GradientDrawable().apply {
        setColor(color);cornerRadius=dp(8).toFloat();if(stroke!=0)setStroke(dp(2),stroke)
    }
    private fun visibleAt(v:View,x:Float,y:Float):Boolean=
        WindowHitBounds.contains(window.decorView,v,x,y,hitScratch)
    private fun adapterSlotAt(grid:GridView,x:Float,y:Float):Int?{
        if(!visibleAt(grid,x,y))return null
        // Use actual clipped children, not pointToPosition during relayout.
        val first=grid.firstVisiblePosition
        val count=grid.count
        for(i in 0 until grid.childCount){
            val slot=first+i
            if(slot in 0 until count&&visibleAt(grid.getChildAt(i),x,y))return slot
        }
        return null
    }
    private fun cellAt(x:Float,y:Float):Int?{
        widgetScrollGrid?.let{grid->
            if(!visibleAt(grid,x,y))return null
            return grid.visibleCells().entries.firstOrNull{visibleAt(it.value,x,y)}?.key
        }
        val grid=recycledGrid
        if(grid!=null)return adapterSlotAt(grid,x,y)
        return cells.entries.firstOrNull{visibleAt(it.value,x,y)}?.key
    }
    private fun cellView(slot:Int):View?{
        widgetScrollGrid?.let{return it.cell(slot)}
        val grid=recycledGrid ?: return cells[slot]
        val index=GridSlots.visibleChildIndex(slot,grid.firstVisiblePosition,grid.childCount) ?: return null
        return grid.getChildAt(index)
    }
    private fun entryAt(x:Float,y:Float):Entry?{
        val slot=cellAt(x,y)?:return null
        return cellEntries[slot]
    }
    private fun cancelChild(){
        val t=SystemClock.uptimeMillis()
        val ev=MotionEvent.obtain(downAt.coerceAtMost(t),t,MotionEvent.ACTION_CANCEL,downX,downY,0)
        try{super.dispatchTouchEvent(ev)}finally{ev.recycle()}
    }
    private fun cancelHold(){hold?.let{handler.removeCallbacks(it)};hold=null}
    private fun clearHighlight(){
        highlighted?.background=originalBackground
        highlighted=null;originalBackground=null
    }
    private fun clearGesture(){
        cancelHold();handler.removeCallbacks(hoverTick)
        clearHighlight()
        overlay?.let{if(::surface.isInitialized)surface.removeView(it)}
        overlay=null;floating=null;hint=null;folderScroll=null;quickGrid=null;quickEntries=emptyList();quickTick?.let{handler.removeCallbacks(it)};quickTick=null;targets.clear()
        drag=null;quickFolder=null;hovered=null;downEntry=null;expanded=false
        tracking=false;gestureClaimed=false;pointer=-1
    }
    private fun finishGesture(){
        clearGesture()
        if(refreshAfterGesture){refreshAfterGesture=false;refresh()}
    }
    private fun overlayFrame():FrameLayout{
        val layer=FrameLayout(this).apply{id=R.id.gesture_overlay}
        surface.addView(layer,FrameLayout.LayoutParams(-1,-1))
        overlay=layer
        return layer
    }
    private fun addHint(layer:FrameLayout){
        hint=text("").apply{gravity=Gravity.CENTER;setBackground(rounded(0xB022303A.toInt()));textSize=13f}
        layer.addView(hint,FrameLayout.LayoutParams(-1,dp(36),Gravity.TOP).apply{
            leftMargin=root.paddingLeft+dp(4);rightMargin=root.paddingRight+dp(4);topMargin=root.paddingTop
        })
    }
    private fun beginDrag(e:Entry,extend:Boolean){
        if(workspace.locked||!tracking||workspace.get(e.id)==null)return
        cancelHold();cancelChild();gestureClaimed=true;drag=e
        val layer=overlayFrame();addHint(layer)
        floating=icon(e).apply{alpha=.92f;setBackground(rounded(0xAA344B60.toInt()));elevation=dp(20).toFloat()}
        layer.addView(floating,FrameLayout.LayoutParams(dp(54),dp(54)))
        if(extend)showDragActions()
        updateDrag(lastX,lastY)
    }
    private fun targetRow(name:String,target:Target,depth:Int=0)=text(name).apply{
        textSize=12f;maxLines=2;minHeight=dp(40);setPadding(dp(6+depth.coerceAtMost(6)*8),dp(4),dp(4),dp(4))
        setBackground(rounded(0xB02C3B49.toInt()));targets[this]=target
    }
    private fun showDragActions(){
        val source=drag?:return;val layer=overlay?:return
        if(expanded)return;expanded=true
        val width=(surface.width*.38f).toInt().coerceIn(dp(100),dp(210))
        val right=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setBackground(rounded(0x88313D48.toInt()))}
        val tree=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
        tree.addView(targetRow(getString(R.string.desktop),Target("folder",Workspace.ROOT)))
        for((e,depth) in workspace.folderTargets(orientation())){
            if(workspace.canMoveInto(source.id,e.id))tree.addView(targetRow(label(e),Target("folder",e.id),depth))
        }
        val sc=ScrollView(this).apply{isFillViewport=false;addView(tree)}
        folderScroll=sc
        right.addView(sc,LinearLayout.LayoutParams(-1,0,1f))
        if(source.id!=Workspace.ARCHIVE) right.addView(targetRow(getString(R.string.remove),Target("remove",source.id)).apply{
            setBackground(rounded(0xB0773434.toInt()))
        })
        layer.addView(right,FrameLayout.LayoutParams(width,-1,Gravity.END or Gravity.TOP).apply{
            topMargin=root.paddingTop+dp(40);bottomMargin=root.paddingBottom+dp(4);rightMargin=root.paddingRight
        })
        val left=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setBackground(rounded(0x88313D48.toInt()))}
        left.addView(text(label(source)).apply{textSize=12f})
        if(source.kind==Kind.APP){
            left.addView(targetRow(getString(R.string.app_info),Target("info",source.id)))
            left.addView(targetRow(getString(R.string.aliases),Target("aliases",source.id)))
            if(!ProfileIdentity.secondary(source.id) && NavigationWindowActions.freeformSupported(this))
                left.addView(targetRow(getString(R.string.nav_float_request),Target("floating",source.id)))
            if(!ProfileIdentity.secondary(source.id))left.addView(targetRow(getString(R.string.individual_icon),Target("icon",source.id)))
            catalog[source.id].orEmpty().drop(1).forEachIndexed{i,a->
                left.addView(targetRow(a.label.toString()+" · "+a.componentName.shortClassName,Target("activity",source.id,activity=i+1)))
            }
        }else if(source.kind==Kind.WEB||source.kind==Kind.PINNED){
            left.addView(targetRow(getString(R.string.aliases),Target("aliases",source.id)))
        }else if(source.kind==Kind.FOLDER){
            if(source.id!=Workspace.NEW&&source.id!=Workspace.ARCHIVE)left.addView(targetRow(getString(R.string.rename),Target("rename",source.id)))
            left.addView(targetRow(getString(R.string.folder_appearance),Target("style",source.id)))
            if(workspace.extractableApps(source.id).isNotEmpty())left.addView(targetRow(getString(R.string.extract_folder_apps),Target("extract",source.id)))
        }
        layer.addView(ScrollView(this).apply{addView(left)},FrameLayout.LayoutParams(width,dp(220),Gravity.START or Gravity.CENTER_VERTICAL).apply{leftMargin=root.paddingLeft})
        floating?.bringToFront()
    }
    private fun targetAt(x:Float,y:Float):Pair<View?,Target?>{
        targets.entries.firstOrNull{visibleAt(it.key,x,y)}?.let{return it.key to it.value}
        val slot=cellAt(x,y)?:return null to null
        val e=cellEntries[slot]
        return cellView(slot) to Target("cell",e?.id.orEmpty(),slot)
    }
    private fun actionFor(target:Target,now:Long):DropAction{
        val e=drag?:return DropAction.NONE
        return DropPlan.resolve(e,workspace.get(target.id),now-hoverAt,workspace.collision)
    }
    private fun preview(target:Target?):String{
        val e=drag?:return ""
        if(target==null)return label(e)
        if(target.type=="folder")return getString(R.string.move_to,workspace.get(target.id)?.let(::label)?:getString(R.string.desktop))
        if(target.type=="remove")return getString(R.string.remove)
        if(target.type=="rename")return getString(R.string.rename)
        if(target.type=="style")return getString(R.string.folder_appearance)
        if(target.type=="extract")return getString(R.string.extract_folder_apps)
        if(target.type=="floating")return getString(R.string.nav_float_request)
        if(target.type=="info")return getString(R.string.app_info)
        if(target.type=="aliases")return getString(R.string.aliases)
        if(target.type=="icon")return getString(R.string.individual_icon)
        if(target.type=="activity")return getString(R.string.launch_activity)
        return getString(when(actionFor(target,SystemClock.uptimeMillis())){
            DropAction.NONE->R.string.cancel_move;DropAction.MOVE->R.string.move_here
            DropAction.CREATE_FOLDER->R.string.create_folder;DropAction.INTO_FOLDER->R.string.move_here
            DropAction.SWAP->R.string.swap;DropAction.APPEND_DISPLACED->R.string.append;DropAction.SHIFT->R.string.shift
        })
    }
    private fun scrollAtEdge(sc:ScrollView?,x:Float,y:Float):Boolean{
        if(sc==null||!visibleAt(sc,x,y))return false
        val delta=edgeScrollDelta(y,hitScratch.top,hitScratch.bottom)
        if(delta!=0&&sc.canScrollVertically(if(delta<0)-1 else 1))sc.scrollBy(0,delta)
        // The folder-action panel consumes edge scrolling even at its limits.
        return true
    }
    private fun edgeScrollDelta(y:Float,top:Float,bottom:Float):Int{
        val edge=dp(30)
        return when{
            y<top+edge->-dp(24)
            y>bottom-edge->dp(24)
            else->0
        }
    }
    private fun scrollAdapterAtEdge(grid:GridView?,x:Float,y:Float){
        val g=grid ?: return
        if(!visibleAt(g,x,y))return
        val delta=edgeScrollDelta(y,hitScratch.top,hitScratch.bottom)
        if(delta!=0&&g.canScrollVertically(if(delta<0)-1 else 1)){clearHighlight();g.scrollListBy(delta)}
    }
    private fun scheduleHover(){
        handler.removeCallbacks(hoverTick)
        handler.postDelayed(hoverTick,60)
    }
    private fun updateDrag(x:Float,y:Float,reschedule:Boolean=true){
        lastX=x;lastY=y
        val (sx,sy)=WindowHitBounds.origin(window.decorView,surface) ?: (0f to 0f)
        floating?.apply{translationX=x-sx-width.coerceAtLeast(dp(54))/2f;translationY=y-sy-dp(60)}
        val (view,target)=targetAt(x,y)
        if(target!=hovered||view!==highlighted){
            val changed=target!=hovered
            clearHighlight();hovered=target;if(changed)hoverAt=SystemClock.uptimeMillis()
            if(view!=null){highlighted=view;originalBackground=view.background;view.background=rounded(0x8879BFC6.toInt(),0xFFD4F7FF.toInt())}
        }
        hint?.let{view->
            val next=preview(target)
            if(!android.text.TextUtils.equals(view.text,next))view.text=next
        }
        if(reschedule)scheduleHover()
    }
    private fun mutate(panelEdit:String?=null,block:()->Boolean):Boolean{
        flushFolderPanels()
        val before=workspace.snapshot();val newVisible=workspace.showNew;val init=workspace.initialized
        val activePanels=if(before.any{it.parent==Workspace.ROOT&&it.panel(orientation())!=null}){
            val (w,h)=workspaceArea(cellDp());panelPlan(widgetDesktop(w,h,cellDp())).expanded
        }else emptyList()
        if(!block()){workspace.restore(before,init);workspace.showNew=newVisible;return false}
        if(activePanels.isNotEmpty()){
            val (w,h)=workspaceArea(cellDp())
            val next=panelPlan(widgetDesktop(w,h,cellDp())).expanded
            val protected=activePanels.filter{old->old.id!=panelEdit&&workspace.get(old.id)?.let{it.parent==Workspace.ROOT&&it.panel(orientation())!=null}==true&&(old.id!=Workspace.NEW||workspace.showNew)}
            if(!next.containsAll(protected)){workspace.restore(before,init);workspace.showNew=newVisible;return false}
        }
        if(persist())return true
        workspace.restore(before,init);workspace.showNew=newVisible;return false
    }
    private fun commitDrop(e:Entry,target:Target?,action:DropAction){
        if(target==null||workspace.locked||workspace.get(e.id)==null){render();return}
        var ok=true
        when(target.type){
            "folder"->ok=mutate{workspace.moveInto(e.id,target.id,orientation(),capacityFor(target.id))}
            "cell"->ok=when(action){
                DropAction.NONE->true
                DropAction.CREATE_FOLDER->mutate{workspace.mergeApps(e.id,target.id,Workspace.newFolderId(),getString(R.string.create_folder))}
                DropAction.INTO_FOLDER->mutate{workspace.moveInto(e.id,target.id)}
                else->mutate{workspace.place(e.id,cellParent,target.slot,orientation(),capacityFor(cellParent))}
            }
            "style"->{render();styleDialog(e);return}
            "extract"->{render();extractFolderDialog(e.id);return}
            "rename"->{render();nameDialog(label(e)){if(mutate{workspace.rename(e.id,it)})render()};return}
            "aliases"->{render();editAliases(e);return}
            "icon"->{render();editAppIcon(e);return}
            "info"->{render();catalog[e.id]?.firstOrNull()?.let{runCatching{launcher.startAppDetailsActivity(it.componentName,it.user,null,null)}};return}
            "floating"->{
                render()
                val info=catalog[e.id]?.firstOrNull() ?: return
                if(info.user!=Process.myUserHandle())return
                val offerRoot=NavigationGestureService.shortcutRootAvailable() &&
                    NavigationFreeform.safeComponent(info.componentName.flattenToShortString())
                val message=getString(R.string.nav_float_hint)+if(offerRoot)"\n\n"+getString(R.string.nav_float_root_hint) else ""
                val dialog=AlertDialog.Builder(this).setTitle(label(e)).setMessage(message)
                    .setPositiveButton(R.string.nav_float_request){_,_->start(info,e.id,true)}
                    .setNegativeButton(android.R.string.cancel,null)
                if(offerRoot)dialog.setNeutralButton(R.string.nav_float_root_request){_,_->
                    start(info,e.id,floating=true,adjustWindow=true)
                }
                dialog.show().getButton(AlertDialog.BUTTON_NEUTRAL)?.filterTouchesWhenObscured=true
                return
            }
            "activity"->{render();val info=catalog[e.id]?.getOrNull(target.activity);if(info!=null)start(info,e.id) else documentMessage(R.string.profile_unavailable);return}
            "remove"->{
                if(e.kind==Kind.FOLDER)ok=mutate{workspace.deleteFolder(e.id)}
                else if(e.kind==Kind.WEB||e.kind==Kind.PINNED)ok=mutate{workspace.deleteShortcut(e.id)}
                else{
                    render()
                    val info=catalog[e.id]?.firstOrNull()
                    if(info!=null)runCatching{
                        if(info.user==Process.myUserHandle())startActivity(Intent(Intent.ACTION_DELETE,Uri.fromParts("package",info.componentName.packageName,null)))
                        else launcher.startAppDetailsActivity(info.componentName,info.user,null,null)
                    }
                        .onFailure{Toast.makeText(this,R.string.launch_error,Toast.LENGTH_SHORT).show()}
                    return
                }
            }
        }
        if(!ok)Toast.makeText(this,R.string.cancel_move,Toast.LENGTH_SHORT).show()
        render()
    }
    private fun styleDialog(e:Entry){
        if(workspace.locked)return
        val canExtract=workspace.extractableApps(e.id).isNotEmpty()
        workspaceDialogs.appearance(canExtract,e.parent==Workspace.ROOT&&e.id!=Workspace.ARCHIVE){action->
            when(action){
                FolderAppearanceAction.PANEL->folderPanelSizeDialog(e.id)
                FolderAppearanceAction.EXTRACT->extractFolderDialog(e.id)
                FolderAppearanceAction.SYMBOL->workspaceDialogs.symbol{key->
                    if(mutate{workspace.setFolderSymbol(e.id,key)})render()
                }
                FolderAppearanceAction.MODES->folderModeDialog(e)
                FolderAppearanceAction.COLOR->workspaceDialogs.color{color->
                    if(mutate{workspace.styleFolder(e.id,color,null)})render()
                }
                FolderAppearanceAction.APP_ICON->{
                    val apps=workspace.folderApps(e.id,orientation(),true)
                    workspaceDialogs.appIcon(apps.map(::label)){index->
                        if(mutate{workspace.styleFolder(e.id,e.folderColor,apps[index].id)})render()
                    }
                }
            }
        }
    }
    internal fun startInlineFolderEdit(id:String):Boolean{
        if(workspace.locked||searching||settings||!ready||currentFolder!=Workspace.ROOT||inlineSession.active)return false
        val host=folderPanelViews[id] ?: return false
        val content=host.parent as? ViewGroup ?: return false
        if(content.width<=0||host.width<=0||host.height<=0)return false
        flushFolderPanels()
        val scroll=widgetScrollGrid
        val viewport:View=scroll ?: content
        val o=orientation()
        val cell=cellDp()
        val fixed=fixedRequested()
        val (w,h)=workspaceArea(cell)
        val records=widgetShelf.records()
        val layout=widgetDesktop(w,h,cell,widgetTiles(records,cell))
        val initialRect=panelPlan(layout).expanded.firstOrNull{it.id==id}?.rectangle ?: return false
        val logical=if(scroll==null)layout.metrics else layout.metrics.copy(
            rows=(content.height/layout.metrics.rowHeight).coerceAtLeast(layout.metrics.rows),remainder=0)
        if(!initialRect.fits(logical))return false
        val initial=WidgetGridCell(-2,initialRect.anchor,initialRect.columns,initialRect.rows)
        val reserved=layout.grid.flatMap{it.slots(logical.columns)}.toSet()
        val baseline=workspace.snapshot()
        val originalScroll=scroll?.scrollY
        if(scroll!=null&&WindowHitBounds.visible(window.decorView,host)==null)scroll.scrollTo(0,host.top)
        fun candidate(rect:WidgetGridCell)=FolderPanelGeometry.proposed(baseline,id,o,rect.rectangle(),logical,reserved)!=null
        val editorSurface=surface
        val geometry=InlineEditorGeometry(window.decorView,editorSurface,host,content,viewport,logical)
        fun commit(rect:WidgetGridCell):Boolean{
            val (nowW,nowH)=workspaceArea(cellDp())
            if(workspace.locked||orientation()!=o||fixedRequested()!=fixed||cellDp()!=cell||
                w!=nowW||h!=nowH||widgetShelf.records()!=records||workspace.snapshot()!=baseline||!candidate(rect))return false
            val offset=scroll?.scrollY ?: 0
            if(!mutate(id){workspace.setFolderPanel(id,o,rect.rectangle(),logical,reserved)})return false
            closeInlineEditor(false,restoreScroll=false)
            currentFolder=Workspace.ROOT;render()
            widgetScrollGrid?.let{grid->grid.post{if(widgetScrollGrid===grid)grid.scrollTo(0,offset)}}
            if(refreshAfterGesture){refreshAfterGesture=false;refresh()}
            return true
        }
        clearGesture()
        val chrome=InlineEditorChrome(this,logical,R.string.folder_panel_editor_hint,R.string.folder_panel_collapse)
        val layer=chrome.layer
        val collapseAction:()->Unit=collapseAction@{
            if(!inlineSession.isCurrent(layer))return@collapseAction
            // Collapse at the original position, not an uncommitted draft.
            if(!commit(initial.copy(columns=1,rows=1)))documentMessage(R.string.widget_no_space)
        }
        val editor=WidgetInlineEditorView(this,initial,true,true,{if(surface===editorSurface)geometry.current() else null},
            {delta->scroll?.scrollBy(0,delta)},remove=collapseAction){rect->
            val valid=candidate(rect);chrome.describe(rect,valid);valid
        }
        chrome.populate(editor,root,window.decorView,host,viewport,
            cancel={if(inlineSession.isCurrent(layer))closeInlineEditor()},secondary=collapseAction)
        chrome.applyButton.setOnClickListener{
            if(!inlineSession.isCurrent(layer))return@setOnClickListener
            if(!editor.valid||!commit(editor.draft))documentMessage(R.string.widget_no_space)
        }
        return inlineSession.open(root,editorSurface,layer,editor,scroll,originalScroll)
    }
    internal fun resizeFolderPanel(id:String,columns:Int,rows:Int):Boolean{
        if(workspace.locked||!ready)return false
        val e=workspace.get(id) ?: return false
        val o=orientation()
        val (w,h)=workspaceArea(cellDp())
        val layout=widgetDesktop(w,h,cellDp())
        val metrics=panelMetrics(layout)
        val reserved=layout.grid.flatMap{it.slots(metrics.columns)}.toSet()
        val rect=GridRectangle(e.slot(o),columns,rows)
        val offset=widgetScrollGrid?.scrollY
        if(!mutate(id){workspace.setFolderPanel(id,o,rect,metrics,reserved)})return false
        currentFolder=Workspace.ROOT;render()
        offset?.let{y->widgetScrollGrid?.let{grid->grid.post{if(widgetScrollGrid===grid)grid.scrollTo(0,y)}}}
        return true
    }
    private fun folderPanelSizeDialog(id:String){
        if(workspace.locked)return
        val e=workspace.get(id) ?: return
        if(e.kind!=Kind.FOLDER||e.parent!=Workspace.ROOT||id==Workspace.ARCHIVE)return
        val o=orientation();val state=e.panel(o)
        val (w,h)=workspaceArea(cellDp())
        val metrics=panelMetrics(widgetDesktop(w,h,cellDp()))
        val sizes=FolderPanelChoices.at(metrics.columns,metrics.rows,e.slot(o))
        if(sizes.widths.isEmpty()||sizes.heights.isEmpty()){documentMessage(R.string.widget_no_space);return}
        workspaceDialogs.panelSize(sizes,state?.columns ?: 1,state?.rows ?: 1){columns,rows->
            if(orientation()!=o||!resizeFolderPanel(id,columns,rows))documentMessage(R.string.widget_no_space)
        }
    }
    private fun folderModeDialog(e:Entry){
        if(workspace.locked)return
        workspaceDialogs.modes(folderAccess(e.id)){mask->
            if(mutate{workspace.setFolderModes(e.id,mask)}){
                normalFolderOverride=null;render()
            }
        }
    }
    private fun beginQuick(folder:Entry){
        cancelHold();cancelChild();gestureClaimed=true;quickFolder=folder
        val layer=overlayFrame()
        val panel=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setBackground(rounded(0xDD263543.toInt()))}
        panel.addView(text(label(folder)))
        val entries=workspace.folderApps(folder.id,orientation())
        quickEntries=entries
        val grid=GridView(this).apply{
            numColumns=5;stretchMode=GridView.STRETCH_COLUMN_WIDTH
            horizontalSpacing=0;verticalSpacing=0
            isVerticalScrollBarEnabled=false;setSelector(android.R.color.transparent)
            adapter=object:BaseAdapter(){
                override fun getCount()=entries.size
                override fun getItem(position:Int)=entries[position]
                override fun getItemId(position:Int)=position.toLong()
                override fun getView(position:Int,convertView:View?,parent:ViewGroup):View{
                    val v=icon(entries[position],convertView as? BadgeIcon,54)
                    v.layoutParams=AbsListView.LayoutParams(-1,dp(54))
                    v.isClickable=false;v.isFocusable=false
                    return v
                }
            }
        }
        quickGrid=grid
        panel.addView(grid,LinearLayout.LayoutParams(-1,0,1f))
        layer.addView(panel,FrameLayout.LayoutParams(-1,(surface.height*.65f).toInt(),Gravity.TOP).apply{
            topMargin=root.paddingTop+dp(6);leftMargin=root.paddingLeft+dp(6);rightMargin=root.paddingRight+dp(6)
        })
        quickTick=object:Runnable{
            override fun run(){
                if(quickFolder==null)return
                scrollAdapterAtEdge(quickGrid,lastX,lastY);updateQuick(lastX,lastY)
                handler.postDelayed(this,60)
            }
        }.also{handler.postDelayed(it,60)}
    }
    private fun updateQuick(x:Float,y:Float){
        val g=quickGrid
        val position=g?.let{adapterSlotAt(it,x,y)} ?: AdapterView.INVALID_POSITION
        val entry=quickEntries.getOrNull(position)
        val target=entry?.let{Target("quick",it.id)}
        val view=if(g==null||entry==null)null else GridSlots.visibleChildIndex(position,g.firstVisiblePosition,g.childCount)?.let{g.getChildAt(it)}
        if(view!==highlighted||target!=hovered){
            clearHighlight();hovered=target
            view?.let{highlighted=it;originalBackground=it.background;it.background=rounded(0x9979BFC6.toInt(),0xFFD4F7FF.toInt())}
        }
    }
    internal fun gestureStateForTest():String{
        fun bounds(v:View?):String{
            if(v==null)return "null"
            val origin=WindowHitBounds.origin(window.decorView,v)
            val rect=WindowHitBounds.visible(window.decorView,v)
            return "origin=$origin layout=(${v.left},${v.top},${v.right},${v.bottom}) attached=${v.isAttachedToWindow} rect=$rect"
        }
        val grid=recycledGrid
        return "ready=$ready tracking=$tracking claimed=$gestureClaimed locked=${workspace.locked} "+
            "holdPending=${hold!=null} source=${downEntry?.id} drag=${drag?.id} "+
            "folder=$currentFolder searching=$searching settings=$settings "+
            "down=($downX,$downY) slot=${cellAt(downX,downY)} resumed=$updateResumed "+
            "decor=${bounds(window.decorView)} grid=${bounds(grid)} first=${bounds(grid?.getChildAt(0))}"
    }
    override fun dispatchTouchEvent(ev:MotionEvent):Boolean{
        if(ev.actionMasked==MotionEvent.ACTION_DOWN){
            cancelWidgetPress();widgetPressClaimed=false
            if(!loadFailed&&::root.isInitialized&&!inlineSession.active&&!workspace.locked&&!settings&&!searching){
                val hit=inlineWidgetHosts.entries.firstOrNull{visibleAt(it.value,ev.x,ev.y)}
                if(hit!=null){
                    val id=hit.key;val view=hit.value;val downTime=ev.downTime
                    widgetPressX=ev.x;widgetPressY=ev.y
                    widgetPress=Runnable{
                        widgetPress=null
                        if(!updateResumed||inlineWidgetHosts[id]!==view||workspace.locked||inlineSession.active)return@Runnable
                        val now=SystemClock.uptimeMillis()
                        val cancel=MotionEvent.obtain(downTime.coerceAtMost(now),now,MotionEvent.ACTION_CANCEL,widgetPressX,widgetPressY,0)
                        try{super.dispatchTouchEvent(cancel)}finally{cancel.recycle()}
                        widgetPressClaimed=startInlineWidgetEdit(id)
                    }.also{handler.postDelayed(it,ViewConfiguration.getLongPressTimeout().toLong())}
                }
            }
        }else if(widgetPressClaimed){
            if(ev.actionMasked==MotionEvent.ACTION_UP||ev.actionMasked==MotionEvent.ACTION_CANCEL)widgetPressClaimed=false
            return true
        }else if(widgetPress!=null){
            val slop=ViewConfiguration.get(this).scaledTouchSlop
            if(ev.actionMasked!=MotionEvent.ACTION_MOVE||kotlin.math.abs(ev.x-widgetPressX)>slop||kotlin.math.abs(ev.y-widgetPressY)>slop)cancelWidgetPress()
        }
        if(loadFailed||!::root.isInitialized||inlineSession.active)return super.dispatchTouchEvent(ev)
        if(ev.actionMasked==MotionEvent.ACTION_DOWN){
            clearGesture();swallowGestureTail=false
            if(searching||settings||!ready||widgetView?.let{visibleAt(it,ev.x,ev.y)}==true||
                inlineWidgetViews.any{visibleAt(it,ev.x,ev.y)})return super.dispatchTouchEvent(ev)
            tracking=true;pointer=ev.getPointerId(0)
            downX=ev.x;downY=ev.y
            lastX=downX;lastY=downY;downAt=ev.downTime;downEntry=entryAt(downX,downY)
            downBlank=downEntry==null&&visibleAt(root,downX,downY)&&dockView?.let{visibleAt(it,downX,downY)}!=true
            swipeOriginX=downX
            val e=downEntry
            if(e!=null&&!workspace.locked){
                hold=Runnable{if(tracking&&!gestureClaimed)beginDrag(e,false)}.also{handler.postDelayed(it,DropPlan.HOLD_MS)}
            }
            val handled=super.dispatchTouchEvent(ev)
            return handled||tracking
        }
        if(swallowGestureTail){
            if(ev.actionMasked==MotionEvent.ACTION_UP||ev.actionMasked==MotionEvent.ACTION_CANCEL)swallowGestureTail=false
            return true
        }
        if(!tracking)return super.dispatchTouchEvent(ev)
        if(ev.actionMasked==MotionEvent.ACTION_POINTER_DOWN||ev.actionMasked==MotionEvent.ACTION_CANCEL){
            val claimed=gestureClaimed
            finishGesture()
            if(claimed){swallowGestureTail=ev.actionMasked!=MotionEvent.ACTION_CANCEL;return true}
            return super.dispatchTouchEvent(ev)
        }
        if(ev.findPointerIndex(pointer)<0){cancelChild();finishGesture();swallowGestureTail=true;return true}
        val x=ev.x;val y=ev.y
        if(ev.actionMasked==MotionEvent.ACTION_MOVE){
            lastX=x;lastY=y
            if(drag!=null){
                if(!expanded&&x-swipeOriginX< -dp(18)&&kotlin.math.abs(x-swipeOriginX)>kotlin.math.abs(y-downY)*1.25f)showDragActions()
                updateDrag(x,y);return true
            }
            if(quickFolder!=null){updateQuick(x,y);return true}
            if(gestureClaimed)return true
            val dx=x-downX;val dy=y-downY
            val slop=ViewConfiguration.get(this).scaledTouchSlop
            if(kotlin.math.abs(dx)>slop||kotlin.math.abs(dy)>slop)cancelHold()
            val rootTop=WindowHitBounds.origin(window.decorView,root)?.second ?: 0f
            val scrollCanReturn=(widgetScrollGrid?.canScrollVertically(-1)==true||recycledGrid?.canScrollVertically(-1)==true)
            val top=!scrollCanReturn&&downY>=rootTop+root.paddingTop&&downY<=rootTop+root.paddingTop+dp(60)
            val e=downEntry
            when{
                e!=null&&!workspace.locked&&dx< -dp(18)&&-dx>kotlin.math.abs(dy)*1.35f->{beginDrag(e,true);return true}
                e?.kind==Kind.FOLDER&&folderAccess(e.id).continuous&&dy< -dp(26)&&-dy>kotlin.math.abs(dx)*1.35f->{beginQuick(e);updateQuick(x,y);return true}
                WorkspaceGeometry.searchSwipe(currentFolder==Workspace.ROOT,top,downBlank&&!scrollCanReturn,dx,dy,dp(32).toFloat())->{cancelChild();gestureClaimed=true;search();return true}
                currentFolder==Workspace.ROOT&&dx>dp(42)&&dx>kotlin.math.abs(dy)*1.5f->{cancelChild();gestureClaimed=true;showSettings();return true}
            }
        }
        if(ev.actionMasked==MotionEvent.ACTION_UP){
            cancelHold()
            val source=drag
            if(source!=null){
                updateDrag(x,y,false);val target=hovered
                val action=if(target?.type=="cell")actionFor(target,SystemClock.uptimeMillis())else DropAction.NONE
                finishGesture();commitDrop(source,target,action);return true
            }
            if(quickFolder!=null){
                updateQuick(x,y);val id=hovered?.id;finishGesture()
                if(id!=null)workspace.get(id)?.let(::open)
                return true
            }
            if(gestureClaimed){finishGesture();return true}
            val result=super.dispatchTouchEvent(ev);finishGesture();return result
        }
        return super.dispatchTouchEvent(ev)
    }
    // Android 11–12 fallback only; API 33+ uses the native dispatcher above.
    @SuppressLint("GestureBackNavigation")
    @Deprecated("API 30–32 fallback")
    override fun onBackPressed(){ if(Build.VERSION.SDK_INT<33)handleBack() }
    private fun handleBack(){
        if(loadFailed){finish();return}
        if(inlineSession.active){closeInlineEditor();return}
        if(drag!=null||quickFolder!=null){finishGesture();return}
        if(settings&&settingsPage!=null){settingsPage=null;showSettings();return}
        if(searching||settings){render();return}
        if(currentFolder!=Workspace.ROOT){currentFolder=workspace.get(currentFolder)?.parent?:Workspace.ROOT;render()}
    }
}
