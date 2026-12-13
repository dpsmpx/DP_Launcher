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
import org.json.JSONObject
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
    private val updates by lazy{ReleaseUpdates(this)}
    private val installedHistory by lazy{InstalledHistory(this)}
    private val updatePrefs by lazy{getSharedPreferences("updates",MODE_PRIVATE)}
    private val updateWorker=Executors.newSingleThreadExecutor()
    private var updateBusy=false
    private var updateResumed=false
    private var pendingInstall:ReleaseUpdates.Candidate?=null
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
    private fun embeddedEndpoint()=EmbeddedSearchPolicy.endpoint(contactPrefs.getString("embeddedWebEndpoint","").orEmpty())
    private fun embeddedOptions()=EmbeddedSearchOptions(
        EmbeddedPeriod.fromStored(contactPrefs.all["embeddedWebPeriod"] as? String),
        EmbeddedSafeSearch.fromStored(contactPrefs.all["embeddedWebSafeSearch"] as? String),
        EmbeddedCategory.fromStored(contactPrefs.all["embeddedWebCategory"] as? String))
    private fun embeddedPeriodLabel(period:EmbeddedPeriod)=getString(when(period){
        EmbeddedPeriod.ANY->R.string.search_embedded_period_any
        EmbeddedPeriod.DAY->R.string.search_embedded_period_day
        EmbeddedPeriod.MONTH->R.string.search_embedded_period_month
        EmbeddedPeriod.YEAR->R.string.search_embedded_period_year
    })
    private fun embeddedSafeLabel(safe:EmbeddedSafeSearch)=getString(when(safe){
        EmbeddedSafeSearch.OFF->R.string.search_embedded_safe_off
        EmbeddedSafeSearch.MODERATE->R.string.search_embedded_safe_moderate
        EmbeddedSafeSearch.STRICT->R.string.search_embedded_safe_strict
    })
    private fun embeddedCategoryLabel(category:EmbeddedCategory)=getString(when(category){
        EmbeddedCategory.GENERAL->R.string.search_embedded_category_general
        EmbeddedCategory.NEWS->R.string.search_embedded_category_news
        EmbeddedCategory.IMAGES->R.string.search_embedded_category_images
        EmbeddedCategory.VIDEOS->R.string.search_embedded_category_videos
        EmbeddedCategory.MUSIC->R.string.search_embedded_category_music
        EmbeddedCategory.SCIENCE->R.string.search_embedded_category_science
        EmbeddedCategory.IT->R.string.search_embedded_category_it
    })
    private val hiddenSearchDelegate=lazy{SearchHidden(this)}
    private val hiddenSearch by hiddenSearchDelegate
    private val contactPrefs by lazy{getSharedPreferences("contact_search",MODE_PRIVATE)}
    private fun contactsEnabled()=contactPrefs.getBoolean("enabled",false)
    private fun webSearchEnabled()=contactPrefs.getBoolean("web",true)
    private fun webEngine()=WebSearchEngine.fromStored(prefs.getString("webSearchEngine",null))
    private fun searchOrder()=SearchOrder.fromStored(prefs.getString("searchOrder",null))
    private fun searchOrderLabel(order:SearchOrder)=order.sources.joinToString(" → "){getString(when(it){
        SearchTarget.LOCAL->R.string.search_order_local
        SearchTarget.CONTACT->R.string.search_mode_contacts
        SearchTarget.WEB->R.string.search_mode_web
        else->R.string.search_mode_full
    })}
    private var searchIndex:SearchMatcher.Prepared?=null
    private var searchIndexEntries=emptyList<Entry>()
    private var searchIndexAliases=""
    private var searchIndexExtended=true
    private val activityCreatedAt=SystemClock.elapsedRealtime()
    private var startupStorageMs=0L
    private var startupInitialUiMs=0L
    private var startupCatalogMs=0L
    private var startupReconcileMs=0L
    private var startupRenderMs=0L
    private var startupCatalogDetail=LongArray(5)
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
    private val observedPreference=RawPreferenceSnapshot<Map<String,Long>>()
    private val aliasesPreference=RawPreferenceSnapshot<Map<String,List<String>>>()
    private val historyPreference=RawPreferenceSnapshot<List<String>>()
    private val localStatsPreference=RawPreferenceSnapshot<Map<String,LaunchStat>>()
    private val dockIdsPreference=RawPreferenceSnapshot<List<String>>()
    private val dockModePreference=RawPreferenceSnapshot<DockMode>()
    private val badgeModePreference=RawPreferenceSnapshot<BadgeMode>()
    private val usageMergeCache=UsageSnapshotCache()
    private var reconcileNoOps=0L
    private var createdCells=0L
    private var reusedCells=0L
    private var dockView:View?=null
    private val widgetShelf by lazy{WidgetShelf(this,::scheduleWidgetProviderRefresh)}
    private var renderedWidgets:Map<Int,com.dpsmpx.dplauncher.core.WidgetPresentation> = emptyMap()
    private val widgetProviderRefresh=Runnable{
        if(!activityStarted||isDestroyed||isFinishing||loadFailed||!ready||setupPending||
            searching||settings||currentFolder!=Workspace.ROOT)return@Runnable
        val live=widgetShelf.presentation()
        if(live==renderedWidgets)return@Runnable
        if(tracking||drag!=null||quickFolder!=null||inlineEditLayer!=null){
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
    private var inlineEditLayer:FrameLayout?=null
    private var inlineEditor:WidgetInlineEditorView?=null
    private var inlineRootAccessibility:Int?=null
    private var inlineRootFocusability:Int?=null
    private var inlinePreviousFocus:View?=null
    private var inlineScrollOffset:Int?=null
    private var activityStarted=false
    private fun workspaceArea(cell:Int):Pair<Int,Int>{
        val metrics=PlatformWindow.current(this)
        val inset=displayInsets(metrics.insets,true)
        val (left,right)=edgePadding(metrics.insets)
        return metrics.bounds.width()-left-right to metrics.bounds.height()-inset.top-inset.bottom-dp(12)-dockHeight(cell)
    }
    private fun widgetTile(record:WidgetRecord,info:android.appwidget.AppWidgetProviderInfo,cell:Int):WidgetTile{
        val targetWidth=if(Build.VERSION.SDK_INT>=31&&info.targetCellWidth>0)dp(cell)*info.targetCellWidth.coerceAtMost(100) else 0
        val targetHeight=if(Build.VERSION.SDK_INT>=31&&info.targetCellHeight>0)dp(cell)*info.targetCellHeight.coerceAtMost(100) else 0
        val minimumWidth=maxOf(info.minWidth,targetWidth)
        val minimumHeight=maxOf(info.minHeight,targetHeight)
        val preferred=if(info.resizeMode and android.appwidget.AppWidgetProviderInfo.RESIZE_VERTICAL!=0)dp(record.height(orientation())) else minimumHeight
        return WidgetTile(record.id,record.half(orientation()),minimumWidth,minimumHeight,preferred,record.slot(orientation()),record.span(orientation()))
    }
    private fun widgetPlan(w:Int,h:Int,cell:Int,tiles:List<WidgetTile>):List<WidgetRow>{
        if(tiles.isEmpty())return emptyList()
        val metrics=WorkspaceGeometry.measure(w,h,dp(cell))
        val requiredRows=if(fixedRequested()&&workspace.fitsRoot(orientation(),metrics.capacity)){
            val last=workspace.children(Workspace.ROOT,orientation()).maxOfOrNull{it.slot(orientation())} ?: 0
            last/metrics.columns+1
        }else 1
        val budget=minOf(h/2,h-requiredRows*dp(cell))
        return WidgetShelfLayout.plan(w,budget,dp(96),dp(320),tiles)
    }
    private fun widgetTiles(records:List<WidgetRecord>,cell:Int):List<WidgetTile>{
        if(records.isEmpty())return emptyList()
        val info=widgetShelf.bindings().associate{it.record.id to it.info}
        return records.mapNotNull{record->info[record.id]?.let{widgetTile(record,it,cell)}}
    }
    private fun widgetDesktop(w:Int,h:Int,cell:Int,tiles:List<WidgetTile>):WidgetDesktopLayout{
        val size=dp(cell)
        fun withShelf(rows:List<WidgetRow>)=WorkspaceGeometry.measure(w,h-rows.sumOf{it.height},size)
        val anchored=tiles.filter{it.anchor!=null}
        if(anchored.isNotEmpty()){
            val shelf=widgetPlan(w,h,cell,tiles.filter{it.anchor==null})
            val metrics=withShelf(shelf)
            val occupied=workspace.children(Workspace.ROOT,orientation(),visibleOnly=false).mapTo(hashSetOf()){it.slot(orientation())}
            if(fixedRequested()&&workspace.fitsRoot(orientation(),metrics.capacity)){
                val grid=WidgetGridLayout.plan(w,metrics,dp(96),dp(320),occupied,anchored)
                if(grid!=null)return WidgetDesktopLayout(shelf,grid,metrics)
            }else if(!fixedRequested()){
                // Validate against the bounded logical scroll workspace; the returned
                // metrics describe only the viewport, not thousands of physical rows.
                val logicalRows=(Workspace.MAX_SLOT+metrics.columns)/metrics.columns
                val logical=metrics.copy(rows=logicalRows,remainder=0)
                val grid=WidgetGridLayout.plan(w,logical,dp(96),dp(320),occupied,anchored)
                if(grid!=null)return WidgetDesktopLayout(shelf,grid,metrics)
            }
        }
        // No app relocation or binding deletion when geometry or catalog changes.
        // Fall back to the existing shelf; remember the requested anchors for later.
        val shelf=widgetPlan(w,h,cell,tiles)
        return WidgetDesktopLayout(shelf,emptyList(),withShelf(shelf))
    }
    private fun panelMetrics(layout:WidgetDesktopLayout):GridMetrics{
        val metrics=layout.metrics
        return if(fixedRequested()&&workspace.fitsRoot(orientation(),metrics.capacity))metrics
            else metrics.copy(rows=(Workspace.MAX_SLOT+metrics.columns)/metrics.columns,remainder=0)
    }
    private fun panelPlan(layout:WidgetDesktopLayout):FolderPanelPlan=
        FolderPanelGeometry.plan(workspace.snapshot(),orientation(),panelMetrics(layout),
            layout.grid.flatMap{it.slots(layout.metrics.columns)}.toSet(),
            if(workspace.showNew)emptySet() else setOf(Workspace.NEW))
    private fun widgetChangeAllowed(before:WidgetDesktopLayout,after:WidgetDesktopLayout,expected:Set<Int>,
        editedId:Int?=null,requireShelf:Boolean=false):Boolean{
        if(!WidgetPlacementPolicy.accept(before,after,expected,editedId,requireShelf))return false
        if(workspace.snapshot().none{it.parent==Workspace.ROOT&&it.panel(orientation())!=null})return true
        return panelPlan(after).expanded.containsAll(panelPlan(before).expanded)
    }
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
    private var settingsBody:LinearLayout?=null
    private var rootCapacity=Int.MAX_VALUE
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
        runCatching{installedHistory.observe(updates.installedCode(),updates.version())}
        receivePin(intent)
        runCatching{AutoBackup.schedule(this)}
        if(firstSetup&&state?.getBoolean("setupPending")!=true)openSetup()
    }
    override fun onStart(){super.onStart();activityStarted=true;if(!loadFailed&&widgetShelf.hasWork())widgetShelf.start()}
    override fun onStop(){activityStarted=false;handler.removeCallbacks(widgetProviderRefresh);widgetShelf.stop();super.onStop()}
    override fun onResume(){ super.onResume();updateResumed=true; pinnedIconCache.evictAll(); if(!loadFailed && ::workspace.isInitialized){
        if(setupPending)return
        if(activityStarted&&widgetShelf.hasWork()&&!widgetShelf.isListening())widgetShelf.start()
        if(widgetShelf.hasWork()||renderedWidgets.isNotEmpty())scheduleWidgetProviderRefresh()
        pendingInstall?.let{candidate->
            pendingInstall=null
            if(packageManager.canRequestPackageInstalls())installUpdate(candidate)
        }
        if(updatePrefs.getBoolean("auto",false)&&System.currentTimeMillis()-updatePrefs.getLong("lastAttempt",0L)>=86400000L)checkUpdate(false)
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
    } }
    private fun returnHome(){
        val needsRender=!::surface.isInitialized||currentFolder!=Workspace.ROOT||searching||settings||
            dockEnabled()&&dockMode()!=DockMode.MANUAL
        currentFolder=Workspace.ROOT
        if(needsRender)render() else syncHomeWallpaper(true)
    }
    override fun onNewIntent(intent:Intent){
        super.onNewIntent(intent)
        if(!loadFailed){finishGesture();returnHome();receivePin(intent)}
    }
    override fun onPause(){ cancelWidgetPress();widgetPressClaimed=false;flushFolderPanels();updateResumed=false;searchCancelSubmission?.invoke();cancelContactSearch();cancelEmbeddedWeb();closeInlineEditor(false);clearGesture(); super.onPause() }
    // ConstantState cache is expendable; attached ImageViews retain their own drawables.
    // UI_HIDDEN alone is not memory pressure and should not penalize ordinary HOME return.
    private fun releaseSearchIndex(){
        searchIndex=null;searchIndexEntries=emptyList();searchIndexAliases=""
        observedPreference.clear();usageMergeCache.clear()
        aliasesPreference.clear();historyPreference.clear();localStatsPreference.clear()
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
                iconCache.evictAll();pinnedIconCache.evictAll();releaseSearchIndex();releaseWorkspaceProjections();OfflineCategories.clearCache()
            }
            level>=android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND||
                level==android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> {
                iconCache.trimToSize(48);pinnedIconCache.trimToSize(16);releaseSearchIndex();releaseWorkspaceProjections();OfflineCategories.clearCache()
            }
            // New Android versions primarily deliver UI_HIDDEN. Release only a
            // large, inactive search index; retain icon cache for normal HOME return.
            level==android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN&&
                !searching&&searchIndexEntries.size>=500 -> releaseSearchIndex()
        }
    }
    @Suppress("DEPRECATION")
    override fun onLowMemory(){
        super.onLowMemory()
        iconCache.evictAll();pinnedIconCache.evictAll();releaseSearchIndex();releaseWorkspaceProjections();OfflineCategories.clearCache()
    }
    override fun onDestroy(){ cancelPackageRefresh();widgetScrollGrid?.releasePool();cancelContactSearch();cancelEmbeddedWeb();webWorker.shutdownNow();videoConversion?.close();videoConversion=null; if(profileReceiverRegistered)unregisterReceiver(profileReceiver); NotificationBadges.unobserve(badgeObserver); if(Build.VERSION.SDK_INT>=33)platformBack?.let{onBackInvokedDispatcher.unregisterOnBackInvokedCallback(it)}; handler.removeCallbacksAndMessages(null); if(callbackRegistered){launcher.unregisterCallback(callback);prefs.unregisterOnSharedPreferenceChangeListener(backupSettingsListener)}; worker.shutdownNow(); contactWorker.shutdownNow(); documentWorker.shutdownNow();updateWorker.shutdownNow(); super.onDestroy() }

    private var refreshing=false
    private var lastCatalogScan=0L
    private fun refresh(){
        // A direct refresh supersedes a scheduled package refresh, even if a
        // gesture or in-flight scan will defer its actual work.
        cancelPackageRefresh()
        if(loadFailed||isDestroyed||!callbackRegistered||setupPending)return
        if(tracking||drag!=null||quickFolder!=null||inlineEditLayer!=null){refreshAfterGesture=true;return}
        if(refreshing){packageRefreshBatch.deferRefresh();return}
        packageRefreshBatch.consumeDeferredRefresh()
        refreshing=true
        val forced=catalogDirty;catalogDirty=false
        val changes=iconChanges;iconChanges=CatalogIconChanges.NONE
        val scanStart=SystemClock.elapsedRealtime()
        val includeProfiles=prefs.getBoolean("otherProfiles",false)
        val packId=selectedIconPack()
        val previousPack=iconPack
        val rawOverrides=overrideRaw()
        val previousOverrides=individualIcons
        val reloadPack=packId!=loadedIconPackId||changes.requiresPackReload(packId,previousOverrides.values.mapNotNull{it.pack})
        val previousIndividualPacks=individualPacks
        val trace=catalogRefreshTraceForTest
        val epoch=catalogEpoch.capture()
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
                val metadata=scan.apps.map{(id,a)->
                    catalogEpoch.requireCurrent(epoch)
                    check(!Thread.currentThread().isInterrupted)
                    val info=a.first()
                    val pkg=info.componentName.packageName
                    val label=runCatching{info.label.toString()}.getOrDefault(pkg)
                    val group=labels.group(lookup.matches[pkg],info.applicationInfo.category)
                    CatalogItem(id,label,group?.second,group?.first)
                }
                catalogEpoch.requireCurrent(epoch)
                trace?.metadataCompleted()
                Triple(scan,metadata,lookup.stats.copy(projectionMs=SystemClock.elapsedRealtime()-projectionStart) to lookupMs)
            }
            val metadataEnd=SystemClock.elapsedRealtime()
            val usage=if(allowUsage&&loadedBeforeFinalProfileCheck.isSuccess&&catalogEpoch.isCurrent(epoch))runCatching{systemUsage.read(loadedBeforeFinalProfileCheck.getOrNull()?.first?.apps?.keys?.filter{!ProfileIdentity.secondary(it)}?.toSet() ?: emptySet())}.getOrDefault(emptyMap())else emptyMap()
            val loaded=loadedBeforeFinalProfileCheck.mapCatching{(scan,metadata,stats)->
                catalogEpoch.requireCurrent(epoch)
                val validated=profileCatalog.revalidateSecondary(scan)
                catalogEpoch.requireCurrent(epoch)
                Triple(validated,if(validated===scan)metadata else metadata.filter{it.id in validated.apps},stats)
            }
            val workerEnd=SystemClock.elapsedRealtime()
            if(trace!=null){
                val cpuEnd=android.os.Debug.threadCpuTimeNanos()
                val cpuNs=if(cpuStart>=0&&cpuEnd>=cpuStart)cpuEnd-cpuStart else null
                trace.workerCompleted(cpuNs,SystemClock.elapsedRealtimeNanos()-wallStart)
            }
            runOnUiThread {
                refreshing=false
                if(isDestroyed||loadFailed||!callbackRegistered)return@runOnUiThread
                val superseded=loaded.exceptionOrNull() is CatalogScanEpoch.Superseded
                if(superseded){
                    trace?.earlyAborted()
                    if(!scanInvoked)trace?.preScanSkipped()
                }
                if(tracking||drag!=null||quickFolder!=null||inlineEditLayer!=null){
                    trace?.discarded()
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
                    catalogDirty=true
                    iconChanges=iconChanges.merge(changes)
                    if(packageRefreshBatch.restartAfterStale())refresh()
                    return@runOnUiThread
                }
                loaded.onSuccess { (scanned,metadata,lookup) ->
                    val (nextPack,overrides,packs)=prepared.getOrThrow()
                    lastCategoryLookup=lookup.first
                    categoryLookupSamples.add(lookup.second)
                    if(!ready){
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
                    if(!ready){
                        startupCatalogMs=reconcileStart-scanStart
                        startupCatalogDetail=longArrayOf(packEnd-workerStart,scanEnd-packEnd,
                            metadataEnd-scanEnd,workerEnd-metadataEnd,reconcileStart-workerEnd)
                    }
                    val next=ProfileScanPolicy.merge(scanned.apps,catalog,scanned.summary.personal,temporarilyUnavailable)
                    val mergedMetadata=buildList{
                        for(item in catalogMetadata)if(item.id in next&&item.id !in scanned.apps)add(item)
                        for(item in metadata)if(item.id in next)add(item)
                    }
                    profileSummary=scanned.summary;profileScanCompleted=true
                    val oldVisible=workspace.visibleProfileApps
                    scanScopes=scanned.authoritativeScopes
                    workspace.visibleProfileApps=next.keys.filter(ProfileIdentity::secondary).toSet()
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
                    val observedIds=LinkedHashSet(next.keys)
                    for(e in before)if(e.kind==Kind.APP&&e.id !in next&&!ProfileIdentity.removable(e.id,scanScopes,temporarilyUnavailable))observedIds.add(e.id)
                    recordObserved(observedIds)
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
                    if(!wasReady)startupReconcileMs=SystemClock.elapsedRealtime()-reconcileStart
                    ready=true
                    lastCatalogScan=SystemClock.elapsedRealtime()
                    trace?.published()
                    if(workspace.get(currentFolder)==null && currentFolder!=Workspace.ROOT) currentFolder=Workspace.ROOT
                    if(!searching&&!settings&&(!wasReady||forced||catalogPresentationChanged||oldVisible!=workspace.visibleProfileApps||layoutChanged||oldUsage!=usageSnapshot&&dockEnabled()&&dockMode()!=DockMode.MANUAL)){
                        val renderStart=SystemClock.elapsedRealtime()
                        render(preserveGrid=wasReady)
                        if(!wasReady)startupRenderMs=SystemClock.elapsedRealtime()-renderStart
                    }
                    else if(searching&&(!wasReady||forced||catalogPresentationChanged||oldVisible!=workspace.visibleProfileApps||layoutChanged||oldUsage!=usageSnapshot||resetAllIcons)){
                        val searchIcons=if(resetAllIcons)CatalogIconChanges.FULL else changes.merge(CatalogIconChanges.forIds(changedIcons))
                        refreshSearchResults(searchIcons)
                    }
                }.onFailure { trace?.discarded();markCatalogDirty();hideSecondaryUntilScan();Toast.makeText(this,R.string.launch_error,Toast.LENGTH_SHORT).show() }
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
    private fun resetRoot(){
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
        if(!desktop)lastRenderedFolder=null
        val first=!::surface.isInitialized
        if(first){
            surface=FrameLayout(this)
            wallpaperLayer=FrameLayout(this).apply{
                importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            }
            surface.addView(wallpaperLayer,FrameLayout.LayoutParams(-1,-1))
        }else if(::root.isInitialized)surface.removeView(root)
        syncHomeWallpaper(desktop)
        val video=if(desktop)wallpaperKey?.video else null
        root=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setBackgroundColor(if(desktop)if(activeSolid()!=null||video!=null)Color.TRANSPARENT else backgroundTint() else if(lightUi())0xfff5f7fa.toInt() else 0xff202A34.toInt())
            setPadding(dp(6),dp(6),dp(6),dp(6)) }
        surface.addView(root,FrameLayout.LayoutParams(-1,-1))
        cells.clear();cellEntries=emptyMap();gridScroll=null;widgetScrollGrid=null;recycledGrid=null;settingsBody=null;dockView=null;widgetView=null;inlineWidgetViews.clear();inlineWidgetHosts.clear()
        if(first)setContentView(surface)
        val currentRoot=root
        fun applyStatusBar(){
            if(root!==currentRoot||isDestroyed||!currentRoot.isAttachedToWindow)return
            PlatformWindow.statusBar(this,currentRoot,desktop&&hideStatus())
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
        root.setOnApplyWindowInsetsListener { v,insets ->
            val bars=displayInsets(insets,desktop)
            val ime=PlatformWindow.keyboardBottom(insets)
            val (left,right)=if(!searching&&!settings)edgePadding(insets) else (bars.left+dp(6) to bars.right+dp(6))
            v.setPadding(left,bars.top+dp(6),right,maxOf(bars.bottom,ime)+dp(6))
            insets
        }
        root.requestApplyInsets()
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
    private fun icon(e:Entry,reused:BadgeIcon?=null,cell:Int=cellDp(),accessible:Boolean=true)=(reused ?: BadgeIcon(e)).apply {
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
            setImageDrawable(FolderIconDrawable.make(this@HomeActivity,e,e.folderIcon?.let(::appDrawable)))
        }
        val pad=dp(maxOf(2,(cell-iconDp())/2))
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
    private fun render(preserveGrid:Boolean=false){
        val renderStart=SystemClock.elapsedRealtime()
        val gridAnchor=if(preserveGrid)captureGridAnchor()else null
        val scrollOffset=if(preserveGrid&&currentFolder==Workspace.ROOT)widgetScrollGrid?.scrollY else null
        searching=false;settings=false;resetRoot()
        // The first loading frame does not contain a grid or a widget host.
        // Do not query providers or calculate workspace geometry just to discard it.
        if(!ready&&catalog.isEmpty()){
            root.addView(text(getString(R.string.loading)))
            return
        }
        val (areaWidth,areaHeight)=workspaceArea(cellDp())
        // Folders have no desktop widget shelf/grid: skip provider lookups and root planning.
        val atRoot=currentFolder==Workspace.ROOT
        val widgetLayout=if(atRoot){
            // One binding snapshot supplies both the layout and the comparison baseline.
            val bindings=widgetShelf.bindings()
            renderedWidgets=widgetShelf.presentation(bindings)
            widgetDesktop(areaWidth,areaHeight,cellDp(),bindings.mapNotNull{binding->
                binding.info?.let{widgetTile(binding.record,it,cellDp())}
            })
        }else WidgetDesktopLayout(emptyList(),emptyList(),WorkspaceGeometry.measure(areaWidth,areaHeight,dp(cellDp())))
        val panels=if(atRoot)panelPlan(widgetLayout).expanded else emptyList()
        val widgetRowsForRender=widgetLayout.shelf
        val metrics=widgetLayout.metrics
        val cols=metrics.columns
        val physicalCapacity=metrics.capacity
        if(atRoot)rootCapacity=if(fixedRequested()&&workspace.fitsRoot(orientation(),physicalCapacity))physicalCapacity else Int.MAX_VALUE
        if(currentFolder!=Workspace.ROOT) root.addView(text(workspace.get(currentFolder)?.let(::label)?: "").apply{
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
                                    if(entry==null){frame.removeAllViews();continue}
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
            root.addView(list,LinearLayout.LayoutParams(-1,0,1f))
            root.addView(Button(this).apply{text=getString(R.string.normal_folder);setOnClickListener{normalFolderOverride=currentFolder;render()}})
            recordGridPreparation(renderStart)
            return
        }
        if(currentFolder!=Workspace.ROOT&&folderAccess(currentFolder).row){
            val ranked=UsageRanking.rank(workspace.folderApps(currentFolder,orientation(),true),stats(),true,cols)
            if(ranked.isNotEmpty())root.addView(virtualGrid(ranked,cols))
        }
        cellParent=currentFolder
        val o=orientation()
        val items=workspace.children(currentFolder,o)
        val panelIds=panels.mapTo(hashSetOf()){it.id}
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
        val count=if(fixed)rootCapacity else GridSlots.count(cols,if(desktop)metrics.rows else 2,last)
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
        }else if(desktop&&(widgetLayout.grid.isNotEmpty()||panels.isNotEmpty())){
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
            val grid=GridView(this).apply{
                numColumns=cols;stretchMode=GridView.STRETCH_COLUMN_WIDTH
                horizontalSpacing=0;verticalSpacing=0
                clipToPadding=true;isVerticalScrollBarEnabled=false
                setSelector(android.R.color.transparent)
                adapter=object:BaseAdapter(){
                    override fun getCount()=count
                    override fun getItem(position:Int)=bySlot[position]
                    override fun getItemId(position:Int)=position.toLong()
                    override fun getViewTypeCount()=2
                    override fun getItemViewType(position:Int)=if(bySlot[position]==null)0 else 1
                    override fun getView(position:Int,convertView:View?,parent:ViewGroup):View{
                        val e=bySlot[position]
                        val reusable=if(e==null)convertView?.takeUnless{it is BadgeIcon}else convertView as? BadgeIcon
                        if(reusable==null)createdCells++ else reusedCells++
                        val v=if(e==null)(reusable ?: View(this@HomeActivity)).apply{
                            background=null;contentDescription=getString(R.string.empty_cell)
                        }else icon(e,reusable as? BadgeIcon)
                        v.layoutParams=AbsListView.LayoutParams(-1,if(desktop)metrics.heightAt(position) else dp(cellDp()))
                        v.isClickable=false;v.isLongClickable=false;v.isFocusable=false
                        return v
                    }
                }
                onItemClickListener=AdapterView.OnItemClickListener{_,_,slot,_->bySlot[slot]?.let(::open)}
                onItemLongClickListener=AdapterView.OnItemLongClickListener{_,_,slot,_->
                    if(bySlot[slot]==null){emptyMenu();true}else false
                }
            }
            recycledGrid=grid
            root.addView(grid,LinearLayout.LayoutParams(-1,0,1f))
            restoreGridAnchor(grid,gridAnchor)
        }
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
        if(desktop)markReadyFrame()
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
        observer.addOnPreDrawListener(object:ViewTreeObserver.OnPreDrawListener{
            override fun onPreDraw():Boolean{
                val current=frameRoot.viewTreeObserver
                if(current.isAlive)current.removeOnPreDrawListener(this)
                if(frameRoot===root&&ready&&!searching&&!settings&&currentFolder==Workspace.ROOT&&firstReadyMs==null){
                    firstReadyMs=SystemClock.elapsedRealtime()-activityCreatedAt
                    android.util.Log.i("DPLauncherPerf","startup_storage_ms=$startupStorageMs startup_initial_ui_ms=$startupInitialUiMs startup_catalog_ms=$startupCatalogMs startup_reconcile_ms=$startupReconcileMs startup_render_ms=$startupRenderMs ready_pre_draw_ms=$firstReadyMs")
                    android.util.Log.i("DPLauncherPerf","catalog_pack_ms=${startupCatalogDetail[0]} catalog_scan_ms=${startupCatalogDetail[1]} catalog_metadata_ms=${startupCatalogDetail[2]} catalog_usage_ms=${startupCatalogDetail[3]} catalog_ui_queue_ms=${startupCatalogDetail[4]}")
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
    private fun start(info:LauncherActivityInfo,id:String){
        val entry=workspace.get(id)
        if(entry==null||!ProfileScanPolicy.mayLaunch(ProfileIdentity.secondary(id),prefs.getBoolean("otherProfiles",false),workspace.visible(entry),profileCatalog.launchable(info,id))){
            if(ProfileIdentity.secondary(id))hideSecondaryUntilScan()
            markCatalogDirty();refresh();documentMessage(R.string.profile_unavailable);return
        }
        try{
            (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(root.windowToken,0)
            startedExternal=true;launcher.startMainActivity(info.componentName,info.user,null,null)
            recordLaunch(id)
            if(workspace.get(id)?.unopened==true){mutate{workspace.markOpened(id)};if(::surface.isInitialized)invalidateIcons(surface)}
        }catch(e:Exception){startedExternal=false;if(ProfileIdentity.secondary(id))hideSecondaryUntilScan();markCatalogDirty();refresh();Toast.makeText(this,R.string.launch_error,Toast.LENGTH_SHORT).show()}
    }
    private fun localStats():Map<String,LaunchStat> =
        localStatsPreference.get(prefs.getString("launchStats","{}") ?: "{}"){raw->
            val json=runCatching{JSONObject(raw)}.getOrDefault(JSONObject())
            java.util.Collections.unmodifiableMap(json.keys().asSequence().mapNotNull{key->
                json.optJSONObject(key)?.let{
                    val count=it.optLong("count");val last=it.optLong("last")
                    if(key.isNotBlank()&&count>0&&last>0)key to LaunchStat(count,last) else null
                }
            }.toMap())
        }
    private fun recordLaunch(id:String){
        val old=localStats().toMutableMap();val stat=old[id]
        val now=System.currentTimeMillis()
        if(now<=0)return
        val count=(stat?.count ?: 0L).coerceIn(0L,Long.MAX_VALUE-1)+1
        old[id]=LaunchStat(count,maxOf(stat?.last ?: 0L,now))
        val json=JSONObject();old.forEach{(key,value)->json.put(key,JSONObject().put("count",value.count).put("last",value.last))}
        val raw=json.toString()
        prefs.edit().putString("launchStats",raw).apply()
        localStatsPreference.get(raw){java.util.Collections.unmodifiableMap(old)}
    }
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
    private fun observed():Map<String,Long>{
        return observedPreference.get(prefs.getString("observed","{}") ?: "{}"){raw->
            val data=runCatching{JSONObject(raw)}.getOrDefault(JSONObject())
            data.keys().asSequence().associateWith{data.optLong(it)}
        }
    }
    private fun recordObserved(ids:Set<String>){
        val old=observed()
        if(old.keys==ids)return
        val now=System.currentTimeMillis()
        val next=ids.associateWith{old[it] ?: now}
        val data=JSONObject();next.forEach{(id,t)->data.put(id,t)}
        val raw=data.toString()
        prefs.edit().putString("observed",raw).apply()
        observedPreference.get(raw){next}
    }
    private fun aliases(raw:String=prefs.getString("aliases","{}").orEmpty()):Map<String,List<String>> =
        aliasesPreference.get(raw){value->
            val data=runCatching{JSONObject(value)}.getOrDefault(JSONObject())
            java.util.Collections.unmodifiableMap(data.keys().asSequence().filter{!it.startsWith("folder:")&&!it.startsWith("system:")}.associateWith{id->
                val a=data.optJSONArray(id) ?: JSONArray()
                java.util.Collections.unmodifiableList((0 until a.length()).map{a.optString(it)}.filter{it.isNotBlank()})
            })
        }
    private fun editAliases(e:Entry){
        val edit=EditText(this).apply{setText(aliases()[e.id].orEmpty().joinToString(", "));hint=getString(R.string.alias_hint)}
        AlertDialog.Builder(this).setTitle(R.string.aliases).setView(edit).setPositiveButton(android.R.string.ok){_,_->
            val map=aliases().toMutableMap()
            val values=edit.text.toString().split(',').map{it.trim()}.filter{it.isNotBlank()}.distinct().take(20)
            if(values.isEmpty())map.remove(e.id)else map[e.id]=values
            val data=JSONObject();map.forEach{(id,a)->data.put(id,JSONArray(a))}
            prefs.edit().putString("aliases",data.toString()).apply()
            refreshSearchResults()
        }.setNegativeButton(android.R.string.cancel,null).show()
    }
    private fun matches(q:String,mode:SearchMode):List<Entry>{
        val entries=workspace.searchEntries()
        val raw=prefs.getString("aliases","{}").orEmpty()
        val extended=prefs.getBoolean("extendedSearch",true)
        // Workspace returns the same immutable projection until a committed
        // change. An identity fast path avoids a full catalog comparison per query.
        if(searchIndex==null||raw!=searchIndexAliases||extended!=searchIndexExtended||
            (entries!==searchIndexEntries&&entries!=searchIndexEntries)){
            searchIndex=SearchMatcher.prepare(entries,aliases(raw),extended)
            searchIndexAliases=raw;searchIndexExtended=extended
        }
        searchIndexEntries=entries
        return searchIndex!!.searchMode(q,mode)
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
        if(suggestions.isEmpty()){AlertDialog.Builder(this).setMessage(R.string.no_recommendations).setPositiveButton(android.R.string.ok,null).show();return}
        val selected=BooleanArray(suggestions.size)
        val dialog=AlertDialog.Builder(this).setTitle(R.string.unused_recommendations)
            .setMultiChoiceItems(suggestions.map(::label).toTypedArray(),selected){d,i,v->
                selected[i]=v
                (d as AlertDialog).getButton(AlertDialog.BUTTON_POSITIVE)?.isEnabled=selected.any{it}
            }
            .setPositiveButton(R.string.archive){_,_->
                val ids=if(!workspace.locked)UnusedPolicy.confirmed(suggestions,selected,currentRecommendations()) else null
                if(ids==null){documentMessage(R.string.unused_selection_changed);return@setPositiveButton}
                if(!mutate{ids.all{workspace.moveInto(it,Workspace.ARCHIVE)}}){
                    documentMessage(R.string.unused_selection_changed);return@setPositiveButton
                }
                showSettings()
            }.setNegativeButton(android.R.string.cancel,null).create()
        dialog.show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled=false
    }
    private fun history():List<String> =
        historyPreference.get(prefs.getString("history","[]") ?: "[]"){raw->
            val a=runCatching{JSONArray(raw)}.getOrDefault(JSONArray())
            java.util.Collections.unmodifiableList((0 until a.length()).map{a.optString(it)}.filter{it.isNotBlank()})
        }
    private fun remember(q:String){if(q.isBlank()||!contactPrefs.getBoolean("recordHistory",true))return
        val before=history()
        val next=(listOf(q)+before.filter{it!=q}).take(30)
        if(next==before)return
        val raw=JSONArray(next).toString()
        prefs.edit().putString("history",raw).apply()
        historyPreference.get(raw){java.util.Collections.unmodifiableList(next)}
    }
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
        val title=when(row){
            is SearchRow.App->label(row.entry)
            is SearchRow.History->row.query
            is SearchRow.Contact->row.hit.name
            is SearchRow.Web->(if(row.direct)getString(R.string.search_hidden_url) else getString(R.string.search_hidden_web))+": "+row.url
            is SearchRow.EmbeddedResult->row.hit.title+": "+row.hit.url
            else->return
        }
        val choices=when(row){
            is SearchRow.App->arrayOf(getString(R.string.search_hide_result),getString(R.string.search_edit_aliases))
            is SearchRow.Contact->arrayOf(getString(R.string.search_hide_result),getString(R.string.search_contact_copy_number))
            is SearchRow.EmbeddedResult->arrayOf(getString(R.string.search_hide_result),getString(R.string.search_embedded_copy),getString(R.string.search_embedded_save))
            else->arrayOf(getString(R.string.search_hide_result))
        }
        AlertDialog.Builder(this).setTitle(title).setItems(choices){_,i->
            if(row is SearchRow.Contact&&(!stillVisible()||!updateResumed||!contactsEnabled()||!ContactSearch.allowed(this)))return@setItems
            if(i==0){
                if(hiddenSearch.hide(key,title)){refreshSearchResults();searchUndo?.invoke(key)}
                else Toast.makeText(this,R.string.search_hidden_limit,Toast.LENGTH_SHORT).show()
            }else if(row is SearchRow.App)editAliases(row.entry)
            else if(row is SearchRow.Contact&&i==1){
                val number=SearchSources.dialNumber(row.hit.number)?:return@setItems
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
                val url=EmbeddedSearchPolicy.resultUrl(row.hit.url)?:return@setItems
                if(i==1){
                    try{
                        getSystemService(android.content.ClipboardManager::class.java)
                            .setPrimaryClip(android.content.ClipData.newPlainText(row.hit.title,url))
                        if(Build.VERSION.SDK_INT<33)Toast.makeText(this,R.string.search_embedded_copied,Toast.LENGTH_SHORT).show()
                    }catch(_:Exception){documentMessage(R.string.launch_error)}
                }else if(i==2){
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
        }.setNegativeButton(android.R.string.cancel,null).show()
    }
    private fun chooseSearchOrder(onChanged:()->Unit){
        val orders=SearchOrder.entries
        AlertDialog.Builder(this).setTitle(R.string.search_order_title)
            .setSingleChoiceItems(orders.map(::searchOrderLabel).toTypedArray(),orders.indexOf(searchOrder())){d,i->
                prefs.edit().putString("searchOrder",orders[i].name).apply();d.dismiss();onChanged()
            }.setNegativeButton(android.R.string.cancel,null).show()
    }
    private fun chooseSearchEngine(onChanged:()->Unit){
        val engines=WebSearchEngine.entries
        AlertDialog.Builder(this).setTitle(R.string.search_engine)
            .setSingleChoiceItems(engines.map{it.displayName}.toTypedArray(),engines.indexOf(webEngine())){d,i->
                prefs.edit().putString("webSearchEngine",engines[i].name).apply();d.dismiss();onChanged()
            }.setNegativeButton(android.R.string.cancel,null).show()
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
    private fun storeEmbeddedOptions(editor:android.content.SharedPreferences.Editor,options:EmbeddedSearchOptions)=editor
        .putString("embeddedWebPeriod",options.period.name)
        .putString("embeddedWebSafeSearch",options.safeSearch.name)
        .putString("embeddedWebCategory",options.category.name)

    private class EmbeddedFilterControls(val category:Spinner,val period:Spinner,val safe:Spinner){
        fun selected()=EmbeddedSearchOptions(
            EmbeddedPeriod.entries.getOrNull(period.selectedItemPosition)?:EmbeddedPeriod.ANY,
            EmbeddedSafeSearch.entries.getOrNull(safe.selectedItemPosition)?:EmbeddedSafeSearch.MODERATE,
            EmbeddedCategory.entries.getOrNull(category.selectedItemPosition)?:EmbeddedCategory.GENERAL)
        fun select(options:EmbeddedSearchOptions){
            category.setSelection(options.category.ordinal)
            period.setSelection(options.period.ordinal)
            safe.setSelection(options.safeSearch.ordinal)
        }
    }
    private fun addEmbeddedFilterControls(panel:LinearLayout,initial:EmbeddedSearchOptions):EmbeddedFilterControls{
        fun choices(title:Int,labels:List<String>,selected:Int):Spinner{
            panel.addView(text(getString(title)))
            return Spinner(this).apply{
                adapter=ArrayAdapter(this@HomeActivity,android.R.layout.simple_spinner_item,labels).apply{
                    setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
                }
                contentDescription=getString(title)
                minimumHeight=dp(48)
                setSelection(selected)
                panel.addView(this)
            }
        }
        return EmbeddedFilterControls(
            choices(R.string.search_embedded_category,EmbeddedCategory.entries.map(::embeddedCategoryLabel),initial.category.ordinal),
            choices(R.string.search_embedded_period,EmbeddedPeriod.entries.map(::embeddedPeriodLabel),initial.period.ordinal),
            choices(R.string.search_embedded_safe,EmbeddedSafeSearch.entries.map(::embeddedSafeLabel),initial.safeSearch.ordinal))
    }
    /** The dialog edits a draft. Reset also edits only the draft; network
     * submission remains a separate explicit action in the search list. */
    internal fun showEmbeddedFilters(onChanged:()->Unit,onSetup:()->Unit):AlertDialog{
        val panel=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(16),dp(8),dp(16),dp(8))}
        val controls=addEmbeddedFilterControls(panel,embeddedOptions())
        panel.addView(text(getString(R.string.search_embedded_filter_notice)))
        val setup=Button(this).apply{setText(R.string.search_embedded_settings);isAllCaps=false;minHeight=dp(48)}
        panel.addView(setup)
        val dialog=AlertDialog.Builder(this).setTitle(R.string.search_embedded_filters)
            .setView(ScrollView(this).apply{addView(panel)})
            .setPositiveButton(android.R.string.ok){_,_->
                val options=controls.selected()
                if(options!=embeddedOptions()){
                    storeEmbeddedOptions(contactPrefs.edit(),options).apply()
                    onChanged()
                }
            }.setNegativeButton(android.R.string.cancel,null)
            .setNeutralButton(R.string.search_embedded_filter_reset,null).create()
        setup.setOnClickListener{dialog.dismiss();onSetup()}
        dialog.setOnShowListener{
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener{
                controls.select(EmbeddedSearchOptions.DEFAULT)
            }
        }
        dialog.show()
        return dialog
    }
    private fun configureEmbeddedWeb(onChanged:()->Unit){
        val panel=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(16),dp(8),dp(16),dp(8))}
        panel.addView(text(getString(R.string.search_embedded_notice)))
        val endpoint=EditText(this).apply{
            isSingleLine=true;inputType=android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            filters=arrayOf(android.text.InputFilter.LengthFilter(512))
            hint="https://search.example.org";setText(embeddedEndpoint().orEmpty())
        }
        panel.addView(endpoint)
        val controls=addEmbeddedFilterControls(panel,embeddedOptions())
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
                contactPrefs.edit().remove("embeddedWebEndpoint").apply();changed=true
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
                storeEmbeddedOptions(contactPrefs.edit().putString("embeddedWebEndpoint",valid),controls.selected()).apply()
                changed=true
                dialog.dismiss()
            }
        }
        dialog.show()
    }
    private fun hiddenSearchDialog(){
        val items=hiddenSearch.entries()
        if(items.isEmpty()){
            AlertDialog.Builder(this).setTitle(R.string.search_hidden_manage).setMessage(R.string.search_hidden_empty)
                .setPositiveButton(android.R.string.ok,null).show();return
        }
        val panel=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(16),dp(8),dp(16),dp(8))}
        val filter=EditText(this).apply{hint=getString(R.string.search_hidden_filter);isSingleLine=true}
        val categories=arrayOf("", "app:", "contact:", "history:", "web:")
        val category=Spinner(this).apply{
            adapter=ArrayAdapter(this@HomeActivity,android.R.layout.simple_spinner_dropdown_item,
                listOf(getString(R.string.search_hidden_all_types),getString(R.string.search_order_local),
                    getString(R.string.search_mode_contacts),getString(R.string.search_history),getString(R.string.search_mode_web)))
        }
        val summary=text("")
        val list=ListView(this).apply{choiceMode=ListView.CHOICE_MODE_MULTIPLE}
        val selected=linkedSetOf<String>()
        var visible=emptyList<Map.Entry<String,String>>()
        val adapter=ArrayAdapter<String>(this,android.R.layout.simple_list_item_multiple_choice,ArrayList<String>())
        list.adapter=adapter
        panel.addView(filter);panel.addView(category);panel.addView(summary)
        panel.addView(list,LinearLayout.LayoutParams(-1,dp(280)))
        fun status(){summary.text=getString(R.string.search_hidden_selection,visible.size,items.size,selected.size)}
        fun refreshList(){
            visible=SearchHidden.filtered(items,filter.text.toString(),categories[category.selectedItemPosition.coerceIn(0,categories.lastIndex)])
            adapter.clear();adapter.addAll(visible.map{it.value});list.clearChoices()
            visible.forEachIndexed{i,item->list.setItemChecked(i,item.key in selected)}
            status()
        }
        list.setOnItemClickListener{_,_,i,_->visible.getOrNull(i)?.let{if(list.isItemChecked(i))selected.add(it.key)else selected.remove(it.key)};status()}
        filter.addTextChangedListener(object:TextWatcher{
            override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){}
            override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){refreshList()}
            override fun afterTextChanged(s:Editable?){}
        })
        category.onItemSelectedListener=object:AdapterView.OnItemSelectedListener{
            override fun onItemSelected(parent:AdapterView<*>?,view:View?,position:Int,id:Long){refreshList()}
            override fun onNothingSelected(parent:AdapterView<*>?){}
        }
        refreshList()
        val dialog=AlertDialog.Builder(this).setTitle(R.string.search_hidden_manage).setView(panel)
            .setPositiveButton(R.string.search_hidden_restore_selected,null)
            .setNeutralButton(R.string.search_hidden_restore_all){_,_->
                AlertDialog.Builder(this).setMessage(R.string.search_hidden_restore_confirm)
                    .setPositiveButton(android.R.string.ok){_,_->hiddenSearch.clear();refreshSearchResults()}
                    .setNegativeButton(android.R.string.cancel,null).show()
            }.setNegativeButton(android.R.string.cancel,null).create()
        dialog.setOnShowListener{
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{
                if(selected.isNotEmpty()){hiddenSearch.restoreAll(selected);refreshSearchResults();dialog.dismiss()}
            }
        }
        dialog.show()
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
            val query=EmbeddedSearchPolicy.query(q)
            val options=embeddedOptions()
            return buildList{
                if(direct!=null&&!exclusions.contains("web:"){SearchHidden.web(direct)})add(SearchRow.Web(direct,true))
                if(endpoint!=null&&query!=null){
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
                            !mode.web(webSearchEnabled())||embeddedEndpoint()!=endpoint||embeddedOptions()!=request.options||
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
            if(!searching||searchField!==field||!mode.web(webSearchEnabled()))return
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
    private fun button(label:Int,action:()->Unit){(settingsBody?:root).addView(Button(this).apply{text=getString(label);minHeight=dp(48);isAllCaps=false;setOnClickListener{action()}})}
    private fun toggle(label:Int,checked:Boolean,action:(Boolean)->Unit){(settingsBody?:root).addView(Switch(this).apply{text=getString(label);minHeight=dp(48);setPadding(dp(8),dp(6),dp(8),dp(6));isChecked=checked;setOnCheckedChangeListener{_,v->action(v)}})}
    private enum class SettingsPage(val title:Int){
        WORKSPACE(R.string.settings_workspace),FOLDERS(R.string.settings_folders),SEARCH(R.string.settings_search),
        APPEARANCE(R.string.settings_appearance),SYSTEM(R.string.settings_system),DATA(R.string.settings_data),ABOUT(R.string.settings_about)
    }
    private var settingsPage:SettingsPage?=null
    private fun showSettings(){
        if(!settings)settingsPage=null
        settings=true;searching=false;resetRoot()
        val page=settingsPage
        root.addView(text(getString(R.string.settings)).apply{
            if(Build.VERSION.SDK_INT>=28)isAccessibilityHeading=true
            textSize=20f
        })
        if(page!=null)root.addView(Button(this).apply{
            text=getString(R.string.settings_back);setOnClickListener{settingsPage=null;showSettings()}
        })
        val body=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
        settingsBody=body
        root.addView(ScrollView(this).apply{addView(body)},LinearLayout.LayoutParams(-1,0,1f))
        if(page==null){
            for(item in SettingsPage.values())button(item.title){settingsPage=item;showSettings()}
            return
        }
        body.addView(text(getString(page.title)).apply{if(Build.VERSION.SDK_INT>=28)isAccessibilityHeading=true;textSize=18f})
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
                body.addView(text(getString(R.string.search_order_current,searchOrderLabel(searchOrder()))))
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
                body.addView(text(getString(R.string.search_engine_current,webEngine().displayName)))
                button(R.string.search_embedded_settings){configureEmbeddedWeb{showSettings()}}
                body.addView(text(embeddedEndpoint()?.let{getString(R.string.search_embedded_current,it)}?:getString(R.string.search_embedded_off)))
                if(embeddedEndpoint()!=null){
                    val options=embeddedOptions()
                    body.addView(text(getString(R.string.search_embedded_filter_summary,
                        embeddedPeriodLabel(options.period),embeddedSafeLabel(options.safeSearch))))
                    body.addView(text(getString(R.string.search_embedded_category_current,embeddedCategoryLabel(options.category))))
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
                body.addView(text(getString(R.string.about_description)))
                body.addView(text("dpsmpx · GPL-3.0-only"))
                body.addView(text("https://github.com/dpsmpx/DP_Launcher").apply{
                    android.text.util.Linkify.addLinks(this,android.text.util.Linkify.WEB_URLS)
                })
                val notice=runCatching{assets.open("category_sources.txt").bufferedReader().use{it.readText()}}.getOrNull()
                body.addView(text(notice?:getString(R.string.about_categories_missing)).apply{
                    android.text.util.Linkify.addLinks(this,android.text.util.Linkify.WEB_URLS)
                    setTextIsSelectable(true)
                })
                button(R.string.about_licenses){
                    val licenses=runCatching{assets.open("category_licenses.txt").bufferedReader().use{it.readText()}}.getOrDefault(getString(R.string.about_categories_missing))
                    AlertDialog.Builder(this).setTitle(R.string.about_licenses).setMessage(licenses)
                        .setPositiveButton(android.R.string.ok,null).show()
                }
                body.addView(text("AndroidX Media3 — Apache-2.0\nhttps://github.com/androidx/media").apply{
                    android.text.util.Linkify.addLinks(this,android.text.util.Linkify.WEB_URLS)
                })
            }
            SettingsPage.DATA->{
                button(R.string.backup_title){backupMenu()}
                button(R.string.updates_title){updateMenu()}
                button(R.string.performance_title){performanceDialog()}
            }
        }
    }
    private fun showProfileStatus(){
        val summary=profileSummary
        val personal=when(summary.personal){
            ProfileScanState.READY->R.string.profile_state_ready
            ProfileScanState.EMPTY->R.string.profile_state_empty
            ProfileScanState.QUIET,ProfileScanState.LOCKED->R.string.profile_state_paused
            ProfileScanState.UNAVAILABLE->R.string.profile_state_unavailable
        }
        val text=if(!profileScanCompleted)getString(R.string.profile_scan_pending) else
            getString(R.string.profile_personal_status,getString(personal))+"\n\n"+
            if(!prefs.getBoolean("otherProfiles",false))getString(R.string.profile_secondary_off) else
                getString(R.string.profile_secondary_counts,summary.readyCount,summary.pausedCount,summary.unavailableCount)+
                    (if(summary.enumerationFailed)"\n"+getString(R.string.profile_enumeration_failed) else "")
        AlertDialog.Builder(this).setTitle(R.string.profile_status).setMessage(text)
            .setPositiveButton(android.R.string.ok,null)
            .setNeutralButton(R.string.profile_rescan){_,_->markCatalogDirty();hideSecondaryUntilScan();refresh()}
            .show()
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
        fun sample(label:Int,data:PerfSamples):String{
            val s=data.summary() ?: return getString(label)+": —"
            return getString(label)+": "+getString(R.string.performance_sample,s.count,s.median,s.p95,s.maximum)
        }
        val visible=workspace.snapshot().count{it.kind==Kind.APP}
        val lines=listOf(
            getString(R.string.performance_catalog,visible),
            getString(R.string.performance_pss,android.os.Debug.getPss()/1024.0),
            getString(R.string.performance_cells,createdCells,reusedCells),
            sample(R.string.performance_render,renderSamples),
            sample(R.string.performance_folder_first,firstFolderSamples),
            sample(R.string.performance_folder_repeat,repeatFolderSamples),
            sample(R.string.performance_wallpaper_work,wallpaperTiming.work),
            getString(R.string.performance_wallpaper_fps)+": "+(wallpaperTiming.fps()?.let{String.format(java.util.Locale.getDefault(),"%.1f",it)} ?: "—"),
            sample(R.string.performance_search,searchSamples),
            sample(R.string.performance_scan,scanSamples),
            sample(R.string.performance_category_lookup,categoryLookupSamples),
            lastCategoryLookup?.let{getString(R.string.performance_category_queries,it.packages,it.batchQueries,it.singleQueries)+
                if(it.available)"" else " · "+getString(R.string.performance_category_unavailable)} ?: getString(R.string.performance_category_lookup)+": —",
            sample(R.string.performance_reconcile,reconcileSamples),
            getString(R.string.performance_reconcile_noops,reconcileNoOps),
            getString(R.string.performance_icon_cache,iconCache.size(),
                (iconCache.hitCount()-iconHitBaseline).coerceAtLeast(0),(iconCache.missCount()-iconMissBaseline).coerceAtLeast(0)),
            getString(R.string.performance_pinned_cache,pinnedIconCache.size(),
                (pinnedIconCache.hitCount()-pinnedHitBaseline).coerceAtLeast(0),(pinnedIconCache.missCount()-pinnedMissBaseline).coerceAtLeast(0)),
            getString(R.string.performance_catalog_delta,catalogDeltaCount,iconSelectiveRemovals),
            getString(R.string.performance_first_ready)+": "+(firstReadyMs?.let{"$it ms"} ?: "—"),
            getString(R.string.performance_note)
        )
        AlertDialog.Builder(this).setTitle(R.string.performance_title).setMessage(lines.joinToString("\n\n"))
            .setPositiveButton(android.R.string.ok,null).setNeutralButton(R.string.performance_reset){_,_->
                wallpaperTiming.clear();renderSamples.clear();firstFolderSamples.clear();repeatFolderSamples.clear();seenFolders.clear();lastRenderedFolder=null
                searchSamples.clear();scanSamples.clear();categoryLookupSamples.clear();lastCategoryLookup=null;reconcileSamples.clear();reconcileNoOps=0;createdCells=0;reusedCells=0;resetIconDiagnostics()
            }.show()
    }
    private fun languageMenu(){
        val current=AppLanguage.selected(this)
        val choices=AppLanguage.choices
        val labels=arrayOf(getString(R.string.language_system),"Русский","English")
        AlertDialog.Builder(this).setTitle(R.string.app_language).setSingleChoiceItems(labels,choices.indexOf(current)){d,i->
            d.dismiss()
            if(choices[i]!=current){AppLanguage.set(this,choices[i]);if(Build.VERSION.SDK_INT<33)recreate()}
        }.setNegativeButton(android.R.string.cancel,null).show()
    }
    private fun openChangelog(tag:String?=null,hasLocalizedNotes:Boolean=true){
        val lang=AppLanguage.resolved(this)
        val name=if(lang=="ru")"CHANGELOG.md" else "CHANGELOG.en.md"
        val url=if(tag!=null){
            if(hasLocalizedNotes)ReleaseHistory.changelog(lang,tag) else "https://github.com/"+UpdatePolicy.REPO+"/blob/"+tag+"/docs/CHANGELOG.md"
        }else "https://github.com/"+UpdatePolicy.REPO+"/blob/main/docs/"+name
        runCatching{startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url)))}.onFailure{documentMessage(R.string.launch_error)}
    }
    private fun formatHistory(notes:List<ReleaseNote>,floor:Long?,from:Long,target:Long,heading:String):String{
        val history=ReleaseHistory.since(notes,from,target)
        if(history.isEmpty())return getString(R.string.update_notes_unavailable)
        val lang=AppLanguage.resolved(this)
        val text=heading+"\n\n"+history.joinToString("\n\n"){note->
            note.version+"\n"+note.lines(lang).joinToString("\n"){"• "+it}
        }
        return if(floor!=null&&from<floor)text+"\n\n"+getString(R.string.update_history_partial) else text
    }
    private fun updateNotes(candidate:ReleaseUpdates.Candidate)=formatHistory(candidate.notes,candidate.historyFloor,
        updates.installedCode(),candidate.code,getString(R.string.update_notes_since,updates.version()))
    private fun showInstalledHistory(all:Boolean=false){
        val code=updates.installedCode();val version=updates.version()
        val previous=installedHistory.state().previous?.takeIf{it.code<code&&!all}
        val bundle=installedHistory.bundled(code,version)
        val from=previous?.code ?: (bundle.floor ?: 0L)
        val heading=if(previous!=null)getString(R.string.update_notes_since,previous.name)
            else getString(R.string.update_history_installed,version)
        val dialog=AlertDialog.Builder(this).setTitle(R.string.update_installed_changes)
            .setMessage(formatHistory(bundle.notes,bundle.floor,from,code,heading))
            .setPositiveButton(android.R.string.ok,null)
            .setNeutralButton(R.string.update_changelog,null)
            .apply{if(previous!=null)setNegativeButton(R.string.update_history_all){_,_->showInstalledHistory(true)}}
            .create()
        dialog.setOnShowListener{dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener{openChangelog()}}
        dialog.show()
    }
    private fun updateMenu(){
        fun enabledLabel(key:String)=getString(if(updatePrefs.getBoolean(key,false))R.string.update_on else R.string.update_off)
        val options=arrayOf(getString(R.string.update_check),getString(R.string.update_auto)+": "+enabledLabel("auto"),
            getString(R.string.update_pre)+": "+enabledLabel("pre"),getString(R.string.update_releases),getString(R.string.update_changelog),getString(R.string.update_installed_changes))
        AlertDialog.Builder(this).setTitle(getString(R.string.updates_title)+" · "+updates.version()).setItems(options){_,i->
            when(i){
                0->checkUpdate(true)
                1->{updatePrefs.edit().putBoolean("auto",!updatePrefs.getBoolean("auto",false)).apply();updateMenu()}
                2->{updatePrefs.edit().putBoolean("pre",!updatePrefs.getBoolean("pre",false)).apply();updateMenu()}
                3->runCatching{startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/dpsmpx/DP_Launcher/releases")))}
                4->openChangelog()
                5->showInstalledHistory()
            }
        }.show()
    }
    private fun checkUpdate(manual:Boolean){
        if(updateBusy){if(manual)documentMessage(R.string.update_busy);return}
        updateBusy=true
        updatePrefs.edit().putLong("lastAttempt",System.currentTimeMillis()).apply()
        val pre=updatePrefs.getBoolean("pre",false)
        if(manual)documentMessage(R.string.update_busy)
        updateWorker.execute{
            val result=runCatching{updates.findUpdate(pre)}
            runOnUiThread{
                updateBusy=false
                if(isDestroyed||isFinishing||!updateResumed)return@runOnUiThread
                if(pre!=updatePrefs.getBoolean("pre",false)){
                    if(manual)documentMessage(R.string.update_channel_changed)
                    return@runOnUiThread
                }
                result.onSuccess{scan->
                    val candidate=scan.candidate
                    if(candidate==null){
                        if(manual)documentMessage(if(scan.incomplete)R.string.update_partial_none else R.string.update_none)
                    }else if(manual||updatePrefs.getBoolean("auto",false)){
                        val message=getString(R.string.update_summary,candidate.version,candidate.code,candidate.size/1048576.0)+
                            "\n\n"+updateNotes(candidate)+(if(scan.incomplete)"\n\n"+getString(R.string.update_partial_available) else "")
                        val dialog=AlertDialog.Builder(this).setTitle(R.string.update_available)
                            .setMessage(getString(R.string.update_installed_version,updates.version())+"\n"+message)
                            .setPositiveButton(R.string.update_download){_,_->downloadUpdate(candidate)}
                            .setNeutralButton(R.string.update_changelog,null)
                            .setNegativeButton(android.R.string.cancel,null).create()
                        dialog.setOnShowListener{
                            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener{openChangelog(candidate.tag,candidate.notes.isNotEmpty())}
                        }
                        dialog.show()
                    }
                }.onFailure{if(manual)documentMessage(R.string.update_error)}
            }
        }
    }
    private fun downloadUpdate(candidate:ReleaseUpdates.Candidate){
        if(updateBusy)return
        updateBusy=true;documentMessage(R.string.update_busy)
        updateWorker.execute{
            val result=runCatching{updates.download(candidate)}
            runOnUiThread{
                updateBusy=false
                if(isDestroyed||isFinishing||!updateResumed)return@runOnUiThread
                result.onSuccess{
                    AlertDialog.Builder(this).setTitle(R.string.update_available)
                        .setMessage(getString(R.string.update_verified)+"\n\n"+updateNotes(candidate))
                        .setPositiveButton(R.string.update_install){_,_->installUpdate(candidate)}
                        .setNegativeButton(android.R.string.cancel,null).show()
                }.onFailure{documentMessage(R.string.update_verify_error)}
            }
        }
    }
    private fun installUpdate(candidate:ReleaseUpdates.Candidate){
        if(updateBusy)return
        if(!packageManager.canRequestPackageInstalls()){
            pendingInstall=candidate
            runCatching{startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+packageName)))}
                .onFailure{pendingInstall=null;documentMessage(R.string.update_error)}
            return
        }
        updateBusy=true
        updateWorker.execute{
            val result=runCatching{updates.verified(candidate)}
            runOnUiThread{
                updateBusy=false
                if(isDestroyed||isFinishing||!updateResumed)return@runOnUiThread
                result.onSuccess{
                    val uri=UpdateProvider.uri(this,candidate.digest)
                    val intent=Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    runCatching{startActivity(intent)}.onFailure{documentMessage(R.string.update_error)}
                }.onFailure{documentMessage(R.string.update_verify_error)}
            }
        }
    }
    private fun widgetMenu(){
        if(workspace.locked){documentMessage(R.string.backup_locked);return}
        if(!widgetShelf.recordsReadable()){
            AlertDialog.Builder(this).setTitle(R.string.widgets)
                .setMessage(R.string.widget_records_damaged)
                .setPositiveButton(android.R.string.ok,null).show()
            return
        }
        if(widgetShelf.hasPending()){
            val repair=widgetShelf.pendingNeedsRepair()
            AlertDialog.Builder(this).setTitle(R.string.widgets)
                .setMessage(if(repair)R.string.widget_pending_damaged else R.string.widget_pending)
                .setPositiveButton(if(repair)R.string.widget_pending_reset else R.string.widget_cancel){_,_->
                    if(!workspace.locked){
                        val ok=if(repair)widgetShelf.discardUnverifiedPending() else widgetShelf.cancelPending()
                        if(ok)widgetMenu() else documentMessage(R.string.widget_failed)
                    }
                }
                .setNegativeButton(android.R.string.cancel,null).show()
            return
        }
        val bindings=widgetShelf.bindings()
        val labels=mutableListOf(getString(R.string.widget_add),getString(R.string.widget_health_title))
        labels.addAll(bindings.map{binding->
            val record=binding.record
            val info=binding.info
            val name=info?.let{widgetShelf.label(it)} ?: listOfNotNull(widgetShelf.savedProviderName(record.id),getString(widgetHealthLabel(binding.health))).joinToString(" · ")
            val width=getString(if(record.half(orientation()))R.string.widget_half_width else R.string.widget_full_width)
            val placement=if(record.slot(orientation())!=null)" · "+getString(R.string.widget_grid_requested) else ""
            "$name · $width$placement"
        })
        AlertDialog.Builder(this).setTitle(R.string.widgets).setItems(labels.toTypedArray()){_,index->
            if(!workspace.locked){
                when(index){0->addWidgetDialog();1->widgetHealthDialog();else->bindings.getOrNull(index-2)?.let{editWidgetDialog(it.record.id)}}
            }
        }.setNegativeButton(android.R.string.cancel,null).show()
    }
    private fun widgetHealthLabel(health:WidgetBindingHealth)=when(health){
        WidgetBindingHealth.READY->R.string.widget_health_ready
        WidgetBindingHealth.HOST_UNAVAILABLE->R.string.widget_health_host_unavailable
        WidgetBindingHealth.NOT_OWNED->R.string.widget_health_not_owned
        WidgetBindingHealth.PROVIDER_UNAVAILABLE->R.string.widget_health_provider_unavailable
        WidgetBindingHealth.PROVIDER_CHANGED->R.string.widget_health_provider_changed
    }
    private fun widgetHealthDialog(){
        val bindings=widgetShelf.bindings()
        val message=getString(R.string.widget_health_count,bindings.count{it.health==WidgetBindingHealth.READY},bindings.size)+
            "\n"+getString(if(widgetShelf.isListening())R.string.widget_health_listening else R.string.widget_health_not_listening)+
            "\n\n"+bindings.joinToString("\n\n"){binding->
                val name=binding.info?.let{widgetShelf.label(it)} ?: widgetShelf.savedProviderName(binding.record.id) ?: getString(R.string.widget_unavailable)
                getString(R.string.widget_health_entry,name,binding.record.id,getString(widgetHealthLabel(binding.health)))
            }
        AlertDialog.Builder(this).setTitle(R.string.widget_health_title).setMessage(message)
            .setPositiveButton(android.R.string.ok,null)
            .setNeutralButton(R.string.widget_health_refresh){_,_->
                if(activityStarted&&widgetShelf.hasWork())widgetShelf.start()
                if(!searching&&!settings&&inlineEditLayer==null&&!tracking&&drag==null&&quickFolder==null)render(preserveGrid=true)
                widgetHealthDialog()
            }.show()
    }
    private fun addWidgetDialog(){
        if(widgetShelf.records().size>=WidgetRecord.MAX_COUNT){documentMessage(R.string.widget_limit);return}
        val providers=widgetShelf.providers()
        if(providers.isEmpty()){documentMessage(R.string.widget_none);return}
        val baseLabels=providers.map{widgetShelf.label(it)+" ("+it.provider.packageName+")"}
        val duplicates=baseLabels.groupingBy{it}.eachCount()
        val labels=baseLabels.mapIndexed{i,label->if((duplicates[label] ?: 0)>1)label+" · "+providers[i].provider.shortClassName else label}
        val keys=providers.mapIndexed{i,info->WidgetProviderSearch.Item(i,labels[i],info.provider.className)}
        val panel=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(16),dp(8),dp(16),0)}
        val query=EditText(this).apply{setSingleLine(true);hint=getString(R.string.widget_search);contentDescription=hint}
        val summary=TextView(this)
        val results=ListView(this)
        panel.addView(query);panel.addView(summary);panel.addView(results,LinearLayout.LayoutParams(-1,minOf(dp(280),(resources.displayMetrics.heightPixels*0.36f).toInt()).coerceAtLeast(dp(96))))
        val adapter=ArrayAdapter<String>(this,android.R.layout.simple_list_item_1,ArrayList<String>())
        results.adapter=adapter
        var shown=emptyList<Int>()
        fun filter(){
            shown=WidgetProviderSearch.filter(keys,query.text.toString())
            adapter.clear();adapter.addAll(shown.map{labels[it]});adapter.notifyDataSetChanged()
            summary.text=getString(R.string.widget_search_count,shown.size,providers.size)
        }
        query.addTextChangedListener(object:android.text.TextWatcher{
            override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){}
            override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){filter()}
            override fun afterTextChanged(s:android.text.Editable?){}
        })
        filter()
        val dialog=AlertDialog.Builder(this).setTitle(R.string.widget_add).setView(panel).setNegativeButton(android.R.string.cancel,null).create()
        results.setOnItemClickListener{_,_,position,_->
            if(!workspace.locked)shown.getOrNull(position)?.let{index->
                dialog.dismiss();chooseWidgetWidth(providers[index])
            }
        }
        dialog.show()
    }
    private fun chooseWidgetWidth(selected:android.appwidget.AppWidgetProviderInfo){
        val widths=arrayOf(getString(R.string.widget_full_width),getString(R.string.widget_half_width))
        AlertDialog.Builder(this).setTitle(R.string.widget_width).setItems(widths) widthChoice@{_,choice->
            if(workspace.locked)return@widthChoice
            val info=widgetShelf.currentProvider(selected.provider)
            if(info==null){documentMessage(R.string.widget_provider_changed);return@widthChoice}
            val half=choice==1
            val proposed=widgetTile(WidgetRecord(-1,160,half),info,cellDp())
            if(!widgetFits(widgetShelf.records(),proposed)){documentMessage(R.string.widget_no_space);return@widthChoice}
            runCatching{widgetShelf.begin(info,half);advanceWidget()}.onFailure{
                widgetShelf.cancelPending();documentMessage(R.string.widget_failed)
            }
        }.setNegativeButton(android.R.string.cancel,null).show()
    }
    private fun editWidgetDialog(id:Int){
        val records=widgetShelf.records()
        val index=records.indexOfFirst{it.id==id}
        if(index<0||workspace.locked)return
        val record=records[index]
        val openedOrientation=orientation()
        val info=widgetShelf.info(id)
        val choices=mutableListOf<Pair<Int,()->Unit>>()
        if(info==null&&widgetShelf.recoveryProvider(id)!=null)choices.add(R.string.widget_recover to {recoverWidgetDialog(id)})
        if(info==null)choices.add(R.string.widget_health_title to {widgetHealthDialog()})
        choices.add(R.string.widget_remove to {
            AlertDialog.Builder(this).setMessage(R.string.widget_remove_confirm)
                .setPositiveButton(android.R.string.ok){_,_->if(!workspace.locked){
                    if(!widgetShelf.remove(id))documentMessage(R.string.widget_failed)
                    render()
                }}.setNegativeButton(android.R.string.cancel,null).show()
        })
        if(info!=null){
            choices.add(R.string.widget_width to {
                val widths=arrayOf(getString(R.string.widget_full_width),getString(R.string.widget_half_width))
                AlertDialog.Builder(this).setSingleChoiceItems(widths,if(record.half(orientation()))1 else 0){d,n->
                    val liveInfo=widgetShelf.info(id)
                    if(orientation()==openedOrientation&&widgetShelf.records().firstOrNull{it.id==id}==record&&
                        liveInfo!=null&&(record.slot(openedOrientation)==null||
                            liveInfo.resizeMode and android.appwidget.AppWidgetProviderInfo.RESIZE_HORIZONTAL!=0))
                        changeWidget(record.withHalf(openedOrientation,n==1).withSpan(openedOrientation,null))
                    else documentMessage(R.string.widget_no_space)
                    d.dismiss()
                }.show()
            })
            if(info.resizeMode and android.appwidget.AppWidgetProviderInfo.RESIZE_VERTICAL!=0){
                choices.add(R.string.widget_height to {
                    val values=intArrayOf(96,128,160,192,256,320)
                    AlertDialog.Builder(this).setSingleChoiceItems(values.map{"$it dp"}.toTypedArray(),values.indexOf(record.height(orientation()))){d,n->
                        val liveInfo=widgetShelf.info(id)
                        if(orientation()==openedOrientation&&widgetShelf.records().firstOrNull{it.id==id}==record&&
                            liveInfo!=null&&liveInfo.resizeMode and android.appwidget.AppWidgetProviderInfo.RESIZE_VERTICAL!=0)
                            changeWidget(record.withHeight(openedOrientation,values[n]))
                        else documentMessage(R.string.widget_no_space)
                        d.dismiss()
                    }.show()
                })
            }
        }
        if(info!=null){
            choices.add(R.string.widget_grid_place to {chooseWidgetPosition(id)})
            if(record.slot(orientation())!=null){
                choices.add(R.string.widget_inline_edit to {openInlineWidgetEdit(id)})
                choices.add(R.string.widget_grid_edit to {editWidgetGrid(id)})
            }
        }
        if(info!=null&&record.slot(orientation())!=null)choices.add(R.string.widget_grid_shelf to {
            if(orientation()!=openedOrientation||!returnWidgetToShelf(id))documentMessage(R.string.widget_no_space)
        })
        if(index>0)choices.add(R.string.widget_move_up to {moveWidget(id,-1)})
        if(index<records.lastIndex)choices.add(R.string.widget_move_down to {moveWidget(id,1)})
        AlertDialog.Builder(this).setTitle(info?.let{widgetShelf.label(it)} ?: widgetShelf.savedProviderName(id) ?: getString(R.string.widget_unavailable))
            .setItems(choices.map{getString(it.first)}.toTypedArray()){_,i->if(!workspace.locked)choices[i].second()}
            .setNegativeButton(android.R.string.cancel,null).show()
    }
    /** Returns the actual confirmation dialog; also exercised by disposable device QA. */
    internal fun recoverWidgetDialog(id:Int):AlertDialog?{
        if(workspace.locked||widgetShelf.hasPending())return null
        val record=widgetShelf.records().singleOrNull{it.id==id} ?: return null
        val provider=widgetShelf.recoveryProvider(id) ?: run{documentMessage(R.string.widget_provider_changed);return null}
        return AlertDialog.Builder(this).setTitle(R.string.widget_recover)
            .setMessage(getString(R.string.widget_recover_confirm,widgetShelf.label(provider)))
            .setPositiveButton(R.string.widget_recover){_,_->
                if(workspace.locked||widgetShelf.hasPending())return@setPositiveButton
                val live=widgetShelf.recoveryProvider(id)
                if(live==null||live.provider!=provider.provider||widgetShelf.records().singleOrNull{it.id==id}!=record){
                    documentMessage(R.string.widget_provider_changed);return@setPositiveButton
                }
                if(!widgetFits(widgetShelf.records(),widgetTile(record,live,cellDp()),id)){
                    documentMessage(R.string.widget_no_space);return@setPositiveButton
                }
                runCatching{widgetShelf.begin(live,replacement=id);advanceWidget()}.onFailure{
                    widgetShelf.cancelPending();documentMessage(R.string.widget_failed)
                }
            }.setNegativeButton(android.R.string.cancel,null).show()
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
        inlineEditLayer?.let{layer->(layer.parent as? ViewGroup)?.removeView(layer)}
        if(::root.isInitialized){
            inlineRootAccessibility?.let{root.importantForAccessibility=it}
            inlineRootFocusability?.let{root.descendantFocusability=it}
        }
        if(restoreScroll)inlineScrollOffset?.let{widgetScrollGrid?.scrollTo(0,it)}
        inlinePreviousFocus?.takeIf{it.isAttachedToWindow&&it.isShown}?.requestFocus()
        inlineRootAccessibility=null
        inlineRootFocusability=null
        inlinePreviousFocus=null
        inlineScrollOffset=null
        inlineEditLayer=null
        inlineEditor=null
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
        if(workspace.locked||searching||settings||!ready||currentFolder!=Workspace.ROOT||inlineEditLayer!=null)return false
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
        inlineScrollOffset=scroll?.scrollY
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
        fun geometry():WidgetInlineGeometry?{
            if(host.parent!==content||content.width<=0)return null
            val (sx,sy)=WindowHitBounds.origin(window.decorView,surface) ?: return null
            val (x,y)=WindowHitBounds.origin(window.decorView,content) ?: return null
            val bounds=WindowHitBounds.visible(window.decorView,viewport) ?: return null
            bounds.offset(-sx,-sy)
            return WidgetInlineGeometry(x-sx,y-sy,content.width.toFloat(),bounds,logical)
        }
        clearGesture()
        val layer=FrameLayout(this)
        val bar=LinearLayout(this).apply{
            orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL
            setBackgroundColor(0xe6203039.toInt())
        }
        val cancel=Button(this).apply{setText(android.R.string.cancel);isAllCaps=false}
        val apply=Button(this).apply{setText(R.string.widget_inline_apply);isAllCaps=false}
        val status=TextView(this).apply{setTextColor(Color.WHITE);textSize=12f;gravity=Gravity.CENTER}
        fun describe(rect:WidgetGridCell,valid:Boolean){
            status.text=if(valid)getString(R.string.widget_grid_coordinates,rect.anchor/logical.columns+1,
                rect.anchor%logical.columns+1,rect.columns,rect.rows) else getString(R.string.widget_no_space)
            apply.isEnabled=valid
        }
        val removeAction:()->Unit={
            AlertDialog.Builder(this).setMessage(R.string.widget_remove_confirm)
                .setPositiveButton(android.R.string.ok){_,_->
                    val live=widgetShelf.records().firstOrNull{it.id==id}
                    if(workspace.locked||live!=record||widgetShelf.info(id)?.provider!=info.provider||
                        !widgetShelf.remove(id))documentMessage(R.string.widget_failed)
                    else {closeInlineEditor(false);render();if(refreshAfterGesture){refreshAfterGesture=false;refresh()}}
                }.setNegativeButton(android.R.string.cancel,null).show()
        }
        val editor=WidgetInlineEditorView(this,initial,horizontal,vertical,::geometry,
            {delta->scroll?.scrollBy(0,delta)},remove=removeAction){rect->
            val valid=candidate(rect)!=null;describe(rect,valid);valid
        }
        inlineEditLayer=layer;inlineEditor=editor
        inlineRootAccessibility=root.importantForAccessibility
        inlineRootFocusability=root.descendantFocusability
        inlinePreviousFocus=root.findFocus()
        root.findFocus()?.clearFocus()
        root.descendantFocusability=ViewGroup.FOCUS_BLOCK_DESCENDANTS
        root.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        editor.contentDescription=getString(R.string.widget_inline_hint)+" "+getString(R.string.widget_keyboard_hint)
        layer.addView(editor,FrameLayout.LayoutParams(-1,-1))
        bar.addView(cancel,LinearLayout.LayoutParams(-2,-2))
        bar.addView(status,LinearLayout.LayoutParams(0,-2,1f))
        bar.addView(Button(this).apply{setText(R.string.widget_remove);isAllCaps=false;setOnClickListener{removeAction()}},LinearLayout.LayoutParams(-2,-2))
        bar.addView(apply,LinearLayout.LayoutParams(-2,-2))
        val bounds=WindowHitBounds.visible(window.decorView,host)
        val vp=WindowHitBounds.visible(window.decorView,viewport)
        val toolbarTop=bounds!=null&&vp!=null&&bounds.centerY()>vp.centerY()
        layer.addView(bar,FrameLayout.LayoutParams(-1,-2,if(toolbarTop)Gravity.TOP else Gravity.BOTTOM).apply{
            topMargin=root.paddingTop
            bottomMargin=root.paddingBottom
        })
        describe(initial,editor.valid)
        cancel.setOnClickListener{closeInlineEditor()}
        apply.setOnClickListener{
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
                describe(rect,false);documentMessage(R.string.widget_no_space);return@setOnClickListener
            }
            val offset=scroll?.scrollY ?: 0
            closeInlineEditor(false,restoreScroll=false)
            render()
            widgetScrollGrid?.let{grid->grid.post{grid.scrollTo(0,offset)}}
            if(refreshAfterGesture){refreshAfterGesture=false;refresh()}
        }
        surface.addView(layer,FrameLayout.LayoutParams(-1,-1))
        editor.requestFocus()
        return true
    }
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
        val layout=widgetDesktop(w,h,cell,tiles)
        val initial=layout.grid.firstOrNull{it.id==id} ?: run{
            documentMessage(R.string.widget_no_space);return
        }
        // For scroll mode, show a bounded page that contains the existing rectangle.
        val previewMetrics=if(fixed)layout.metrics else layout.metrics.copy(
            rows=maxOf(layout.metrics.rows,initial.anchor/layout.metrics.columns+initial.rows+1)
                .coerceAtMost(40),remainder=0)
        if(initial.slots(previewMetrics.columns).last()>=previewMetrics.capacity){
            documentMessage(R.string.widget_no_space);return
        }
        val horizontal=info.resizeMode and android.appwidget.AppWidgetProviderInfo.RESIZE_HORIZONTAL!=0
        val vertical=info.resizeMode and android.appwidget.AppWidgetProviderInfo.RESIZE_VERTICAL!=0
        val occupied=workspace.children(Workspace.ROOT,o,visibleOnly=false).mapTo(hashSetOf()){it.slot(o)}
        layout.grid.filter{it.id!=id}.forEach{occupied.addAll(it.slots(layout.metrics.columns))}
        fun proposed(rect:WidgetGridCell):WidgetRecord?{
            if((!horizontal&&rect.columns!=initial.columns)||(!vertical&&rect.rows!=initial.rows))return null
            val height=if(rect.rows==initial.rows)record.height(o) else WidgetGridDraft.heightDp(rect.rows,cell) ?: return null
            val candidate=record.at(o,rect.anchor).withHeight(o,if(rect.rows==initial.rows)(if(o==Orientation.PORTRAIT)record.portraitHeight else record.landscapeHeight)else height)
                .withSpan(o,if(rect.columns==initial.columns)record.span(o)else rect.columns)
            val changed=tiles.map{if(it.id==id)widgetTile(candidate,info,cell)else it}
            val plan=widgetDesktop(w,h,cell,changed)
            return candidate.takeIf{widgetChangeAllowed(layout,plan,layout.ids(),id)&&plan.grid.firstOrNull{it.id==id}==rect&&plan.metrics==layout.metrics}
        }
        var draft=initial
        var valid=true
        val box=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(16),dp(8),dp(16),dp(8))}
        box.addView(text(getString(R.string.widget_grid_edit_hint)))
        val status=text(getString(R.string.widget_grid_coordinates,initial.anchor/layout.metrics.columns+1,
            initial.anchor%layout.metrics.columns+1,initial.columns,initial.rows)).apply{gravity=Gravity.CENTER}
        val editor=WidgetGridEditorView(this,previewMetrics,occupied,initial,horizontal,vertical){rect->
            draft=rect;valid=proposed(rect)!=null
            status.text=if(valid)getString(R.string.widget_grid_coordinates,rect.anchor/layout.metrics.columns+1,
                rect.anchor%layout.metrics.columns+1,rect.columns,rect.rows) else getString(R.string.widget_no_space)
            valid
        }
        editor.contentDescription=getString(R.string.widget_grid_edit_hint)+" "+getString(R.string.widget_keyboard_hint)
        box.addView(editor,LinearLayout.LayoutParams(-1,dp(360)))
        box.addView(status)
        val dialog=AlertDialog.Builder(this).setTitle(R.string.widget_grid_edit).setView(box)
            .setPositiveButton(android.R.string.ok,null).setNegativeButton(android.R.string.cancel,null).create()
        editor.onValidityChanged={ok->dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.isEnabled=ok}
        dialog.setOnShowListener{
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled=editor.isDraftValid()
            editor.requestFocus()
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{
                // Recheck the live provider, layout and records before committing a draft.
                val (nowW,nowH)=workspaceArea(cellDp())
                val current=widgetShelf.records()
                val candidate=if(valid&&!workspace.locked&&fixedRequested()==fixed&&orientation()==o&&cellDp()==cell&&
                    nowW==w&&nowH==h&&current==records)proposed(draft)else null
                val currentInfo=widgetShelf.info(id)
                val live=if(candidate!=null&&currentInfo!=null&&currentInfo.provider==info.provider&&
                    WidgetGridDraft.resizeAllowed(initial,draft,
                        currentInfo.resizeMode and android.appwidget.AppWidgetProviderInfo.RESIZE_HORIZONTAL!=0,
                        currentInfo.resizeMode and android.appwidget.AppWidgetProviderInfo.RESIZE_VERTICAL!=0)){
                    val plan=widgetDesktop(nowW,nowH,cell,widgetTiles(current.map{if(it.id==id)candidate else it},cell))
                    plan.grid.firstOrNull{it.id==id}==draft&&widgetChangeAllowed(layout,plan,layout.ids(),id)&&plan.metrics==layout.metrics
                }else false
                if(candidate==null||!live||!widgetShelf.update(candidate)){
                    documentMessage(R.string.widget_no_space);return@setOnClickListener
                }
                dialog.dismiss();currentFolder=Workspace.ROOT;render()
            }
        }
        dialog.show()
    }
    private fun chooseWidgetPosition(id:Int){
        if(workspace.locked)return
        val fixed=fixedRequested()
        val records=widgetShelf.records()
        val record=records.firstOrNull{it.id==id} ?: return
        val o=orientation()
        val (w,h)=workspaceArea(cellDp())
        val tiles=widgetTiles(records,cellDp())
        val cell=cellDp()
        val full=WorkspaceGeometry.measure(w,h,dp(cell))
        val before=widgetDesktop(w,h,cell,tiles)
        // Enumerate feasible anchors against the same geometry used by render().
        val choices=(0 until full.capacity.coerceAtMost(Workspace.MAX_SLOT+1)).mapNotNull{slot->
            val plan=widgetDesktop(w,h,cellDp(),tiles.map{if(it.id==id)it.copy(anchor=slot)else it})
            val placed=plan.grid.firstOrNull{it.id==id} ?: return@mapNotNull null
            if(!widgetChangeAllowed(before,plan,tiles.map{it.id}.toSet(),id))return@mapNotNull null
            slot to getString(R.string.widget_grid_coordinates,slot/plan.metrics.columns+1,slot%plan.metrics.columns+1,placed.columns,placed.rows)
        }
        if(choices.isEmpty()){documentMessage(R.string.widget_no_space);return}
        AlertDialog.Builder(this).setTitle(R.string.widget_grid_place)
            .setSingleChoiceItems(choices.map{it.second}.toTypedArray(),choices.indexOfFirst{it.first==record.slot(o)}){d,n->
                if(!workspace.locked&&fixedRequested()==fixed&&orientation()==o&&cellDp()==cell&&
                    workspaceArea(cell)==(w to h)&&widgetShelf.records()==records){
                    if(!placeWidgetInGrid(id,choices[n].first))documentMessage(R.string.widget_no_space)
                }else documentMessage(R.string.widget_no_space)
                d.dismiss()
            }.setNegativeButton(android.R.string.cancel,null).show()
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
    private fun chooseAppIcon(){
        if(workspace.locked){documentMessage(R.string.backup_locked);return}
        val entries=workspace.snapshot().filter{it.kind==Kind.APP&&!ProfileIdentity.secondary(it.id)&&it.id in catalog}
            .sortedWith(compareBy<Entry>{it.label.lowercase(java.util.Locale.ROOT)}.thenBy{it.id})
        if(entries.isEmpty())return
        val labels=entries.map{label(it)+" ("+it.id.removePrefix(ProfileIdentity.PERSONAL)+")"}
        AlertDialog.Builder(this).setTitle(R.string.individual_icons).setItems(labels.toTypedArray()){_,i->editAppIcon(entries[i])}
            .setNegativeButton(android.R.string.cancel,null).show()
    }
    private fun editAppIcon(e:Entry){
        if(workspace.locked||e.kind!=Kind.APP||ProfileIdentity.secondary(e.id)||workspace.get(e.id)==null)return
        val current=runCatching{IconOverrideCodec.decode(overrideRaw())[e.id]}.getOrNull()
        val values=arrayOf(getString(R.string.icon_inherit),getString(R.string.icon_pack_system),getString(R.string.icon_choose_drawable))
        val selected=when{current==null->0;current.pack==null->1;else->2}
        AlertDialog.Builder(this).setTitle(getString(R.string.individual_icon)+" · "+label(e))
            .setSingleChoiceItems(values,selected){dialog,i->
                dialog.dismiss()
                when(i){0->saveAppIcon(e.id,null);1->saveAppIcon(e.id,IconOverride(null,null));2->chooseAppIconPack(e)}
            }.setNegativeButton(android.R.string.cancel,null).show()
    }
    private fun chooseAppIconPack(e:Entry){
        val component=catalog[e.id]?.firstOrNull()?.componentName ?: return
        worker.execute{
            val choices=IconPack.discover(this)
            runOnUiThread{
                if(isDestroyed||isFinishing||workspace.locked||workspace.get(e.id)==null)return@runOnUiThread
                if(choices.isEmpty()){documentMessage(R.string.icon_pack_missing);return@runOnUiThread}
                AlertDialog.Builder(this).setTitle(R.string.icon_pack)
                    .setItems(choices.map{it.second+" ("+it.first+")"}.toTypedArray()){_,i->
                        val pkg=choices[i].first
                        worker.execute{
                            val pack=IconPack.load(this,pkg)
                            runOnUiThread{
                                if(isDestroyed||isFinishing||workspace.locked||workspace.get(e.id)==null)return@runOnUiThread
                                if(pack==null)documentMessage(R.string.icon_pack_missing)
                                else chooseDrawable(e.id,pkg,pack,pack.mappedName(component).orEmpty())
                            }
                        }
                    }.setNegativeButton(android.R.string.cancel,null).show()
            }
        }
    }
    private fun chooseDrawable(id:String,pkg:String,pack:IconPack,initial:String){
        if(workspace.locked)return
        val field=EditText(this).apply{hint=getString(R.string.icon_drawable_search);setSingleLine(true);setText(initial)}
        AlertDialog.Builder(this).setTitle(R.string.icon_drawable_search).setView(field)
            .setPositiveButton(android.R.string.ok){_,_->
                if(workspace.locked)return@setPositiveButton
                val q=field.text.toString().take(128)
                worker.execute{
                    val matches=pack.names(q)
                    runOnUiThread{
                        if(isDestroyed||isFinishing||workspace.locked||workspace.get(id)==null)return@runOnUiThread
                        if(matches.isEmpty()){documentMessage(R.string.icon_no_matches);chooseDrawable(id,pkg,pack,q);return@runOnUiThread}
                        AlertDialog.Builder(this).setTitle(R.string.icon_choose_drawable)
                            .setItems(matches.toTypedArray()){_,i->
                                val chosen=matches[i]
                                val drawable=pack.drawable(chosen)
                                if(drawable==null){documentMessage(R.string.icon_no_matches);return@setItems}
                                val preview=ImageView(this).apply{setImageDrawable(drawable);scaleType=ImageView.ScaleType.FIT_CENTER;minimumHeight=dp(96);setPadding(dp(16),dp(16),dp(16),dp(16))}
                                AlertDialog.Builder(this).setTitle(chosen).setView(preview)
                                    .setPositiveButton(android.R.string.ok){_,_->saveAppIcon(id,IconOverride(pkg,chosen))}
                                    .setNegativeButton(android.R.string.cancel,null).show()
                            }.setNeutralButton(R.string.icon_drawable_search){_,_->chooseDrawable(id,pkg,pack,q)}
                            .setNegativeButton(android.R.string.cancel,null).show()
                    }
                }
            }.setNegativeButton(android.R.string.cancel,null).show()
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
                val ids=listOf("")+choices.map{it.first}
                val names=listOf(getString(R.string.icon_pack_system))+choices.map{it.second+" ("+it.first+")"}
                val selected=selectedIconPack()
                AlertDialog.Builder(this).setTitle(R.string.icon_pack)
                    .setMessageIfMissing(selected,ids)
                    .setSingleChoiceItems(names.toTypedArray(),ids.indexOf(selected)){dialog,index->
                        prefs.edit().putString("iconPack",ids[index]).apply()
                        iconPack=null;loadedIconPackId="";iconCache.evictAll()
                        markCatalogDirty();refresh();dialog.dismiss()
                    }.setNegativeButton(android.R.string.cancel,null).show()
            }
        }
    }
    private fun AlertDialog.Builder.setMessageIfMissing(selected:String,ids:List<String>):AlertDialog.Builder{
        // A missing pack is retained for reinstall; no app or layout is modified.
        if(selected.isNotEmpty()&&selected !in ids)setTitle(getString(R.string.icon_pack_missing))
        return this
    }
    private fun selectDock(){
        if(workspace.locked)return
        val entries=workspace.snapshot().filter{workspace.visible(it)&&it.kind!=Kind.FOLDER&&!workspace.isArchived(it.id)}.sortedBy{label(it).lowercase(java.util.Locale.ROOT)}
        val selected=BooleanArray(entries.size){entries[it].id in dockIds()}
        val dialog=AlertDialog.Builder(this).setTitle(R.string.dock_select)
            .setMultiChoiceItems(entries.map(::label).toTypedArray(),selected){d,i,v->
                if(v&&selected.count{it}>=12){(d as AlertDialog).listView.setItemChecked(i,false);documentMessage(R.string.dock_limit)}
                else selected[i]=v
            }.setPositiveButton(android.R.string.ok){_,_->
                if(!workspace.locked){
                    val wanted=entries.filterIndexed{i,_->selected[i]}.map{it.id}
                    val ordered=(dockIds().filter{it in wanted}+wanted).distinct().take(12)
                    prefs.edit().putString("dockIds",JSONArray(ordered).toString()).putString("dockMode","MANUAL").apply()
                }
            }.setNegativeButton(android.R.string.cancel,null).create()
        dialog.show()
    }
    private fun choosePercent(){
        val values=intArrayOf(0,15,30,50,70,85,100)
        AlertDialog.Builder(this).setSingleChoiceItems(values.map{"$it%"}.toTypedArray(),values.indexOf(prefs.getInt("wallpaperDim",50))){d,i->
            prefs.edit().putInt("wallpaperDim",values[i]).apply();d.dismiss()
        }.show()
    }
    private fun backupMenu(){
        val options=arrayOf(getString(R.string.backup_export),getString(R.string.backup_import),getString(R.string.inventory_export),getString(R.string.inventory_import),getString(R.string.backup_recover),getString(R.string.backup_encrypt_export),getString(R.string.backup_share),getString(R.string.backup_auto),getString(R.string.backup_local),getString(R.string.backup_external_copies),getString(R.string.wallpaper_archive_export),getString(R.string.wallpaper_archive_import),getString(R.string.wallpaper_library_export),getString(R.string.wallpaper_library_import))
        AlertDialog.Builder(this).setTitle(R.string.backup_title).setItems(options){_,i->
            when(i){
                0->pickDocument(true,810,"application/json","dp-launcher-backup.json")
                1->if(!workspace.locked)pickDocument(false,811,"*/*","")else documentMessage(R.string.backup_locked)
                2->AlertDialog.Builder(this).setItems(InventoryFormat.values().map{it.name}.toTypedArray()){_,n->
                    pendingFormat=InventoryFormat.values()[n];pickDocument(true,812,pendingFormat.mime,"dp-launcher-apps."+pendingFormat.extension)
                }.show()
                3->pickDocument(false,813,"*/*","")
                4->if(!workspace.locked)documentTask({documents.decode(documents.recoveryText())}){previewBackup(it)}else documentMessage(R.string.backup_locked)
                5->pickDocument(true,814,"application/octet-stream","dp-launcher-backup.dpb")
                6->shareBackupDialog()
                7->autoBackupMenu()
                8->localBackups()
                9->externalBackups()
                10->AlertDialog.Builder(this).setMessage(R.string.wallpaper_archive_export_notice).setNegativeButton(android.R.string.cancel,null).setPositiveButton(android.R.string.ok){_,_->pickDocument(true,824,"application/zip","dp-wallpaper-media.zip")}.show()
                11->if(!workspace.locked)pickDocument(false,823,"application/zip","")else documentMessage(R.string.backup_locked)
                12->AlertDialog.Builder(this).setMessage(R.string.wallpaper_library_export_notice).setNegativeButton(android.R.string.cancel,null)
                    .setPositiveButton(android.R.string.ok){_,_->pickDocument(true,825,"application/zip","dp-wallpaper-library.zip")}.show()
                13->if(!workspace.locked)AlertDialog.Builder(this).setMessage(R.string.wallpaper_library_import_notice)
                    .setNegativeButton(android.R.string.cancel,null).setPositiveButton(android.R.string.ok){_,_->
                        if(!workspace.locked)pickDocument(false,826,"application/zip","")
                    }.show()else documentMessage(R.string.backup_locked)
            }
        }.show()
    }
    private fun pickDocument(create:Boolean,code:Int,mime:String,name:String){
        if(documentBusy)return
        val intent=Intent(if(create)Intent.ACTION_CREATE_DOCUMENT else Intent.ACTION_OPEN_DOCUMENT).apply{
            addCategory(Intent.CATEGORY_OPENABLE);type=mime
            if(create)putExtra(Intent.EXTRA_TITLE,name)
        }
        runCatching{startActivityForResult(intent,code)}.onFailure{documentMessage(R.string.backup_failed)}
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
    private fun passwordDialog(confirm:Boolean,action:(CharArray)->Unit){
        val box=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(16),dp(8),dp(16),dp(8))}
        fun field()=EditText(this).apply{hint=getString(R.string.backup_password);inputType=android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD;isSaveEnabled=false;isSingleLine=true}
        val first=field();box.addView(first)
        val second=if(confirm)field().also{box.addView(it)}else null
        val d=AlertDialog.Builder(this).setTitle(R.string.backup_password).setView(box).setPositiveButton(android.R.string.ok,null).setNegativeButton(android.R.string.cancel,null).create()
        d.setOnShowListener{d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{
            if(first.text.isEmpty()||first.text.length>1024||(second!=null&&!first.text.toString().contentEquals(second.text))){
                first.error=getString(R.string.backup_password_error);return@setOnClickListener
            }
            val pass=CharArray(first.text.length){first.text[it]};first.text.clear();second?.text?.clear();d.dismiss()
            action(pass)
        }};d.show()
    }
    private fun readBackup(raw:String){
        if(BackupCrypto.encrypted(raw))passwordDialog(false){pass->
            documentTask({try{documents.decode(BackupCrypto.decrypt(raw,pass))}finally{pass.fill(0.toChar())}}){previewBackup(it)}
        }else documentTask({documents.decode(raw)}){previewBackup(it)}
    }
    private fun shareBackupDialog(){
        AlertDialog.Builder(this).setItems(arrayOf(getString(R.string.backup_share_plain),getString(R.string.backup_encrypt_export))){_,i->
            val raw=documents.encode(workspace,prefs)
            if(i==0)documentTask({BackupShareProvider.create(this,raw,false)}){shareUri(it,false)}
            else passwordDialog(true){pass->
                documentTask({try{val m=BackupCrypto.newMaterial(pass);try{BackupShareProvider.create(this,BackupCrypto.encrypt(raw,m),true)}finally{m.key.fill(0)}}finally{pass.fill(0.toChar())}}){shareUri(it,true)}
            }
        }.show()
    }
    private fun shareUri(uri:Uri,encrypted:Boolean){
        val intent=Intent(Intent.ACTION_SEND).apply{
            type=if(encrypted)"application/octet-stream" else "application/json"
            putExtra(Intent.EXTRA_STREAM,uri);clipData=android.content.ClipData.newRawUri("Backup",uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching{startActivity(Intent.createChooser(intent,getString(R.string.backup_share)))}.onFailure{documentMessage(R.string.backup_failed)}
    }
    private fun autoBackupMenu(){
        val p=autoPrefs
        val last=p.getLong("lastSuccess",0L)
        val status=if(last==0L)getString(R.string.backup_never)else java.text.DateFormat.getDateTimeInstance().format(java.util.Date(last))
        val changesEnabled=p.getBoolean("changes",false)
        val changeStatus=if(AutoBackup.pendingChange(p)!=null)
            " · "+getString(if(changesEnabled)R.string.backup_change_pending else R.string.backup_change_paused)
        else ""
        val errorStatus=when(p.getString("lastError",null)){
            null->""
            "schedule_failed"->" · "+getString(R.string.backup_schedule_failed)
            else->" · "+getString(R.string.backup_failed)
        }
        val options=arrayOf(
            getString(R.string.backup_periodic)+": "+p.getBoolean("periodic",false),
            getString(R.string.backup_changes)+": "+changesEnabled+changeStatus,
            getString(R.string.backup_interval)+": "+p.getInt("days",1),
            getString(R.string.backup_retention)+": "+p.getInt("retention",7),
            getString(R.string.backup_auto_encrypted)+": "+p.getBoolean("encrypted",false),
            getString(R.string.backup_last)+": "+status+errorStatus,
            getString(R.string.backup_destination)+": "+getString(if(p.contains("tree"))R.string.backup_external else R.string.backup_local),
            getString(R.string.backup_notify)+": "+p.getBoolean("notifyErrors",false),
            getString(R.string.backup_change_password),
            getString(R.string.backup_now)
        )
        AlertDialog.Builder(this).setTitle(R.string.backup_auto).setItems(options){_,i->
            when(i){
                0,1->{
                    val key=if(i==0)"periodic" else "changes"
                    p.edit().putBoolean(key,!p.getBoolean(key,false)).commit()
                    runCatching{AutoBackup.schedule(this);AutoBackup.changed(this)}.onFailure{documentMessage(R.string.backup_failed)}
                    autoBackupMenu()
                }
                2,3->{
                    val key=if(i==2)"days" else "retention";val values=intArrayOf(1,3,7,14,30)
                    AlertDialog.Builder(this).setItems(values.map{it.toString()}.toTypedArray()){_,n->
                        p.edit().putInt(key,values[n]).commit()
                        runCatching{AutoBackup.schedule(this);AutoBackup.changed(this)}.onFailure{documentMessage(R.string.backup_failed)}
                        autoBackupMenu()
                    }.show()
                }
                4->if(p.getBoolean("encrypted",false)){
                    AlertDialog.Builder(this).setMessage(R.string.backup_disable_encryption).setPositiveButton(android.R.string.ok){_,_->if(p.edit().putBoolean("encrypted",false).commit())AutoBackup.changed(this) else documentMessage(R.string.backup_failed);autoBackupMenu()}.setNegativeButton(android.R.string.cancel,null).show()
                }else passwordDialog(true){pass->
                    documentTask({try{BackupKey(this).configure(pass);check(p.edit().putBoolean("encrypted",true).commit())}finally{pass.fill(0.toChar())}}){AutoBackup.changed(this);autoBackupMenu()}
                }
                6->AlertDialog.Builder(this).setItems(arrayOf(getString(R.string.backup_external),getString(R.string.backup_local))){_,n->
                    if(n==0){
                        val intent=Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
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
        AlertDialog.Builder(this).setTitle(R.string.backup_now)
            .setMessage(getString(R.string.backup_now_confirm,destination,protection,p.getInt("retention",7).coerceIn(1,30)))
            .setPositiveButton(android.R.string.ok){_,_->
                documentTask({check(AutoBackup.run(applicationContext,AutoBackup.MANUAL){Thread.currentThread().isInterrupted})}){
                    documentMessage(R.string.backup_saved);autoBackupMenu()
                }
            }.setNegativeButton(android.R.string.cancel,null).show()
    }
    private fun externalBackups(){
        val selected=autoPrefs.getString("tree",null)
        if(selected==null){documentMessage(R.string.backup_no_external);return}
        val target=SafBackupTarget(this,Uri.parse(selected))
        documentTask({target.copies()}){copies->
            if(copies.isEmpty()){documentMessage(R.string.backup_never);return@documentTask}
            val date=java.text.DateFormat.getDateTimeInstance()
            val labels=copies.map{
                date.format(java.util.Date(it.timestamp))+" · "+getString(if(it.encrypted)R.string.backup_protected else R.string.backup_unprotected)
            }
            AlertDialog.Builder(this).setTitle(R.string.backup_external_copies).setItems(labels.toTypedArray()){_,index->
                val copy=copies[index]
                AlertDialog.Builder(this).setTitle(copy.name).setItems(arrayOf(getString(R.string.backup_import),getString(R.string.backup_share))){_,choice->
                    if(choice==0&&workspace.locked){documentMessage(R.string.backup_locked);return@setItems}
                    if(choice==0)documentTask({
                        check(autoPrefs.getString("tree",null)==selected)
                        target.read(copy)
                    }){readBackup(it)}
                    else documentTask({
                        check(autoPrefs.getString("tree",null)==selected)
                        val raw=target.read(copy)
                        BackupShareProvider.create(this,raw,copy.encrypted)
                    }){shareUri(it,copy.encrypted)}
                }.show()
            }.show()
        }
    }
    private fun localBackups(){
        val copies=AutoBackup.copies(this)
        if(copies.isEmpty()){documentMessage(R.string.backup_never);return}
        AlertDialog.Builder(this).setTitle(R.string.backup_local).setItems(copies.map{it.name}.toTypedArray()){_,i->
            val f=copies[i]
            AlertDialog.Builder(this).setItems(arrayOf(getString(R.string.backup_import),getString(R.string.backup_share))){_,choice->
                if(choice==0){
                    if(!workspace.locked)documentTask({AutoBackup.readCopy(this,f)}){readBackup(it)}else documentMessage(R.string.backup_locked)
                }else documentTask({BackupShareProvider.create(this,AutoBackup.readCopy(this,f),f.extension=="dpb")}){shareUri(it,f.extension=="dpb")}
            }.show()
        }.show()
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
        val installed=catalog.keys.filter{!ProfileIdentity.secondary(it)}.map{it.removePrefix("app:")}.toSet()
        val missing=items.filter{it.packageName !in installed}
        val message=getString(R.string.inventory_summary,items.size,items.size-missing.size,missing.size)+"\n\n"+
            missing.take(100).joinToString("\n"){it.label.ifBlank{it.packageName}+" · "+it.packageName}
        AlertDialog.Builder(this).setTitle(R.string.inventory_import).setMessage(message).setPositiveButton(android.R.string.ok,null).show()
    }
    private fun previewBackup(decoded:BackupDocuments.Decoded){
        if(workspace.locked||!ready){documentMessage(R.string.backup_locked);return}
        val incoming=decoded.workspace
        val entries=incoming.snapshot()
        val absent=entries.count{it.kind==Kind.APP&&it.id !in catalog}
        AlertDialog.Builder(this).setTitle(R.string.backup_import)
            .setMessage(getString(R.string.backup_summary,entries.count{it.kind!=Kind.FOLDER},entries.count{it.kind==Kind.FOLDER},absent))
            .setPositiveButton(android.R.string.ok){_,_->
                if(workspace.locked)return@setPositiveButton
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
            }.setNegativeButton(android.R.string.cancel,null).show()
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
        AlertDialog.Builder(this).setTitle(R.string.wallpaper_video)
            .setItems(arrayOf(getString(R.string.wallpaper_video_choose),getString(R.string.wallpaper_video_system),getString(R.string.wallpaper_library_disable),getString(R.string.wallpaper_video_tint),getString(R.string.wallpaper_library_videos))){_,i->
                if(workspace.locked){documentMessage(R.string.backup_locked);return@setItems}
                if(i==0){if(!documentBusy)VideoConversion.choose(this){_,_->pickDocument(false,817,"video/*","")}}
                else if(i==1)systemVideoWallpaper()
                else if(i==3)chooseVideoTint()
                else if(i==4)savedVideoMenu()
                else{
                    prefs.edit().remove(VideoWallpaperStore.KEY).apply()
                    if(!settings&&!searching)render()
                }
            }.setNegativeButton(android.R.string.cancel,null).show()
    }
    private fun savedVideoMenu(){
        if(workspace.locked||documentBusy)return
        val library=WallpaperLibrary(this)
        val ids=runCatching{library.videos()}.getOrElse{documentMessage(R.string.backup_failed);return}
        val active=VideoWallpaperStore.selected(this)
        val labels=ids.map{(if(it==active)"✓ " else "")+library.videoName(it)+" — "+android.text.format.Formatter.formatFileSize(this,VideoWallpaperStore.file(this,it).length())}
        val summary=getString(R.string.wallpaper_library_storage,ids.size,android.text.format.Formatter.formatFileSize(this,library.videoBytes(ids)))
        val thumbnails=WallpaperVideoThumbnails(this,ids,labels)
        val libraryDialog=AlertDialog.Builder(this).setTitle(getString(R.string.wallpaper_library_videos)+" · "+summary)
            .setAdapter(thumbnails){_,index->
                if(workspace.locked||documentBusy)return@setAdapter
                val id=ids[index]
                AlertDialog.Builder(this).setTitle(library.videoName(id)).setItems(arrayOf(
                    getString(R.string.wallpaper_video_apply),getString(R.string.wallpaper_library_rename),
                    getString(R.string.wallpaper_library_reprepare),getString(R.string.wallpaper_library_delete)
                )){_,action->
                    if(workspace.locked||documentBusy)return@setItems
                    when(action){
                        0->previewConvertedVideo(id)
                        1->wallpaperLibraryName(library.videoName(id)){name->
                            check(library.renameVideo(id,name));savedVideoMenu()
                        }
                        2->VideoConversion.choose(this){_,_->
                            if(!workspace.locked&&!documentBusy)prepareVideo(Uri.fromFile(VideoWallpaperStore.file(this,id)))
                        }
                        3->AlertDialog.Builder(this).setTitle(R.string.wallpaper_library_delete)
                            .setMessage(library.videoName(id)).setNegativeButton(android.R.string.cancel,null)
                            .setPositiveButton(android.R.string.ok){_,_->
                                if(workspace.locked||documentBusy)return@setPositiveButton
                                if(runCatching{WallpaperImportJournal(this).pending()!=null}.getOrDefault(true)){
                                    documentMessage(R.string.backup_failed);return@setPositiveButton
                                }
                                if(VideoWallpaperStore.selected(this)==id&&!prefs.edit().remove(VideoWallpaperStore.KEY).commit()){
                                    documentMessage(R.string.backup_failed);return@setPositiveButton
                                }
                                VideoWallpaperStore.delete(this,id)
                                if(VideoWallpaperStore.file(this,id).exists())documentMessage(R.string.backup_failed)
                                else library.forgetVideo(id)
                                if(!settings&&!searching)render()
                                savedVideoMenu()
                            }.show()
                    }
                }.setNegativeButton(android.R.string.cancel,null).show()
            }.setNegativeButton(android.R.string.cancel,null)
            .setNeutralButton(R.string.wallpaper_library_sort){_,_->
                val modes=WallpaperLibrary.Sort.values()
                AlertDialog.Builder(this).setTitle(R.string.wallpaper_library_sort)
                    .setSingleChoiceItems(arrayOf(getString(R.string.wallpaper_library_recent),getString(R.string.wallpaper_library_name),getString(R.string.wallpaper_library_size)),library.videoSort.ordinal){d,i->
                        if(!workspace.locked&&!documentBusy){
                            runCatching{library.videoSort=modes[i]}.onFailure{documentMessage(R.string.backup_failed)}
                            d.dismiss();savedVideoMenu()
                        }
                    }.setNegativeButton(android.R.string.cancel,null).show()
            }
            .setPositiveButton(R.string.wallpaper_video_choose){_,_->
                if(!workspace.locked&&!documentBusy)VideoConversion.choose(this){_,_->pickDocument(false,817,"video/*","")}
            }.create()
        libraryDialog.setOnDismissListener{thumbnails.close()}
        libraryDialog.show()
    }
    private fun wallpaperLibraryName(initial:String,save:(String)->Unit){
        val input=EditText(this).apply{setSingleLine(true);filters=arrayOf(android.text.InputFilter.LengthFilter(120));setText(initial)}
        val dialog=AlertDialog.Builder(this).setTitle(R.string.wallpaper_library_name).setView(input)
            .setNegativeButton(android.R.string.cancel,null).setPositiveButton(android.R.string.ok,null).create()
        dialog.setOnShowListener{dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{
            if(workspace.locked)return@setOnClickListener
            val name=input.text.toString().trim()
            if(name.isEmpty()){input.error=getString(R.string.wallpaper_library_name);return@setOnClickListener}
            runCatching{save(name)}.onSuccess{dialog.dismiss()}.onFailure{documentMessage(R.string.backup_failed)}
        }}
        dialog.show()
    }
    private fun chooseVideoTint(){
        val values=intArrayOf(0,10,20,30,50,70,100)
        AlertDialog.Builder(this).setTitle(R.string.wallpaper_video_tint)
            .setSingleChoiceItems(values.map{"$it%"}.toTypedArray(),values.indexOf(prefs.getInt("dpWallpaperVideoTint",0))){dialog,i->
                if(!workspace.locked){prefs.edit().putInt("dpWallpaperVideoTint",values[i]).apply();if(!settings&&!searching)render()}
                dialog.dismiss()
            }.setNegativeButton(android.R.string.cancel,null).show()
    }
    private fun systemVideoWallpaper(){
        val id=VideoWallpaperStore.selected(this)
        if(id==null||!VideoWallpaperStore.file(this,id).isFile){
            documentMessage(R.string.wallpaper_video_choose);return
        }
        AlertDialog.Builder(this).setTitle(R.string.wallpaper_video_system)
            .setMessage(R.string.wallpaper_video_system_notice)
            .setNegativeButton(android.R.string.cancel,null).setPositiveButton(android.R.string.ok){_,_->
                if(workspace.locked){documentMessage(R.string.backup_locked);return@setPositiveButton}
                val intent=Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
                    .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,android.content.ComponentName(this,DpVideoWallpaperService::class.java))
                runCatching{startActivity(intent)}.onFailure{documentMessage(R.string.wallpaper_unavailable)}
            }.show()
    }
    private fun prepareVideo(uri:Uri){
        if(documentBusy||workspace.locked)return
        documentBusy=true
        val (options,size)=VideoConversion.saved(this)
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
    private fun previewConvertedVideo(id:String){
        var playable=false
        val dialog=AlertDialog.Builder(this).setTitle(R.string.wallpaper_video_preview)
            .setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.wallpaper_video_apply,null).create()
        val preview=VideoWallpaperView(this,VideoWallpaperStore.file(this,id),true){ok->
            playable=ok
            if(dialog.isShowing)dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.isEnabled=ok
        }
        val box=FrameLayout(this).apply{
            setBackgroundColor(Color.BLACK)
            addView(preview,FrameLayout.LayoutParams(-1,dp(300)))
            addView(View(this@HomeActivity).apply{
                setBackgroundColor(DpWallpaperSettings.videoTint(this@HomeActivity))
                importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
            },FrameLayout.LayoutParams(-1,dp(300)))
            addView(DpWallpaperView(this@HomeActivity,videoOverlay=true),FrameLayout.LayoutParams(-1,dp(300)))
        }
        dialog.setView(box)
         dialog.setOnShowListener{
            val button=dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            button.isEnabled=playable
            button.setOnClickListener{
                if(workspace.locked){documentMessage(R.string.backup_locked);return@setOnClickListener}
                if(!playable)return@setOnClickListener
                // A failed archive activation may still own both old and candidate files.
                val pending=runCatching{WallpaperImportJournal(this).pending()!=null}.getOrDefault(true)
                if(pending){
                    documentMessage(R.string.backup_failed)
                    return@setOnClickListener
                }
                val oldGif=GifWallpaperStore.selected(this)
                when(VideoSelection.apply(prefs,id)){
                    VideoSelection.Result.APPLIED->{
                        dialog.dismiss()
                        oldGif?.let{GifWallpaperStore.delete(this,it)}
                        if(!settings&&!searching)render()
                    }
                    VideoSelection.Result.ROLLED_BACK->{
                        // Both prepared videos remain in the library.
                        documentMessage(R.string.wallpaper_video_invalid);dialog.dismiss()
                    }
                    VideoSelection.Result.UNCERTAIN->{
                        // Keep both media files until the persistent selection can be inspected.
                        documentMessage(R.string.wallpaper_video_invalid);dialog.dismiss()
                    }
                }
            }
        }
        dialog.show()
    }
    private fun gifWallpaperMenu(){
        AlertDialog.Builder(this).setTitle(R.string.wallpaper_gif)
            .setItems(arrayOf(getString(R.string.wallpaper_gif_choose),getString(R.string.wallpaper_gif_remove))){_,i->
                if(workspace.locked){documentMessage(R.string.backup_locked);return@setItems}
                if(i==0)pickDocument(false,816,"image/gif","")
                else{
                    prefs.edit().remove(GifWallpaperStore.KEY).apply()
                    GifWallpaperStore.prune(this,null)
                    if(!settings&&!searching)render()
                }
            }.setNegativeButton(android.R.string.cancel,null).show()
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
                    val preview=object:View(this){
                        override fun onDraw(canvas:android.graphics.Canvas){
                            super.onDraw(canvas)
                            val config=DpWallpaperSettings.read(this@HomeActivity).copy(solidColor=null)
                            val power=getSystemService(android.os.PowerManager::class.java)
                            val animate=frame.animated&&WallpaperPolicy.animate(config,isShown&&windowVisibility==VISIBLE,isAttachedToWindow,power.isInteractive,power.isPowerSaveMode)
                            frame.draw(canvas,config,if(animate)SystemClock.elapsedRealtime() else 0L)
                            if(animate)postInvalidateDelayed(WallpaperPolicy.frameDelay(config))
                        }
                    }
                    val box=FrameLayout(this).apply{addView(preview,FrameLayout.LayoutParams(-1,dp(300)))}
                    AlertDialog.Builder(this).setTitle(R.string.wallpaper_preview).setView(box)
                        .setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.wallpaper_dsl_apply){_,_->
                            if(workspace.locked){documentMessage(R.string.backup_locked)}
                            else saveGif(bytes)
                        }.show()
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
        val options=arrayOf(getString(R.string.wallpaper_standard_colors),getString(R.string.wallpaper_custom_color),getString(R.string.wallpaper_solid_reset))
        val builder=AlertDialog.Builder(this)
        // Show the exact selected color in the title, if active.
        builder.setTitle(getString(R.string.wallpaper_solid)+(current?.let{": "+SolidWallpaper.format(it)} ?: ""))
        builder.setItems(options){_,i->
            if(workspace.locked){documentMessage(R.string.backup_locked);return@setItems}
            if(i==2){
                prefs.edit().remove("dpWallpaperSolid").apply()
                if(!settings&&!searching)render()
            }else SolidWallpaperPicker.show(this,current ?: Color.BLACK,i==1){color->
                if(workspace.locked){documentMessage(R.string.backup_locked)}
                else{
                    prefs.edit().putString("dpWallpaperSolid",SolidWallpaper.format(color)).remove(VideoWallpaperStore.KEY).remove(GifWallpaperStore.KEY).putBoolean("dpWallpaperInside",true).apply()
                    if(!settings&&!searching)render()
                }
            }
        }.setNegativeButton(android.R.string.cancel,null).show()
    }
    private fun dpWallpaperMenu(){
        val config=DpWallpaperSettings.read(this)
        val options=arrayOf(
            getString(R.string.wallpaper_internal)+": "+getString(if(prefs.getBoolean("dpWallpaperInside",false))R.string.wallpaper_on else R.string.wallpaper_off),
            getString(R.string.wallpaper_system_live),
            getString(R.string.wallpaper_preview),
            getString(R.string.wallpaper_preset)+": "+getString(wallpaperPresetLabel(config.preset)),
            getString(R.string.wallpaper_palette)+": "+getString(wallpaperPaletteLabel(config.palette)),
            getString(R.string.wallpaper_fps)+": "+config.fps,
            getString(R.string.wallpaper_speed)+": "+config.speed+"%",
            getString(R.string.wallpaper_intensity)+": "+config.intensity+"%",
            getString(R.string.wallpaper_static)+": "+getString(if(config.still)R.string.wallpaper_on else R.string.wallpaper_off),
            getString(R.string.wallpaper_dsl)+": "+getString(if(DpWallpaperSettings.scene(this)!=null)R.string.wallpaper_on else R.string.wallpaper_off),
            getString(R.string.wallpaper_dsl_reset),
            getString(R.string.wallpaper_solid),
            getString(R.string.wallpaper_gif),
            getString(R.string.wallpaper_video),
            getString(R.string.wallpaper_dsl_images),
            getString(R.string.wallpaper_data_sources),
            getString(R.string.wallpaper_dsl_help),
            getString(R.string.wallpaper_library_scripts),
            getString(R.string.wallpaper_library_manager)
        )
        AlertDialog.Builder(this).setTitle(R.string.wallpaper_dp).setItems(options){_,i->
            when(i){
                0->{if(workspace.locked){documentMessage(R.string.backup_locked);return@setItems}
                    prefs.edit().putBoolean("dpWallpaperInside",!prefs.getBoolean("dpWallpaperInside",false)).apply()
                    if(!settings&&!searching)render()
                    dpWallpaperMenu()}
                1->{
                    val intent=Intent(android.app.WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
                        .putExtra(android.app.WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,android.content.ComponentName(this,DpWallpaperService::class.java))
                    runCatching{startActivity(intent)}.onFailure{documentMessage(R.string.wallpaper_unavailable)}
                }
                2->{
                    val frame=wallpaperPreview()
                    AlertDialog.Builder(this).setTitle(R.string.wallpaper_preview).setView(frame).setPositiveButton(android.R.string.ok,null).show()
                }
                3->{
                    val values=WallpaperPreset.values()
                    AlertDialog.Builder(this).setSingleChoiceItems(values.map{getString(wallpaperPresetLabel(it))}.toTypedArray(),config.preset.ordinal){d,n->
                        if(workspace.locked){d.dismiss();return@setSingleChoiceItems}
                        if(runCatching{WallpaperLibrary(this).captureActiveScript()}.isFailure){documentMessage(R.string.backup_failed);return@setSingleChoiceItems}
                        val editor=prefs.edit().putString("dpWallpaperPreset",values[n].name).putBoolean("dpWallpaperInside",true).remove(GifWallpaperStore.KEY).remove("dpWallpaperSolid").remove("dpWallpaperDsl").remove(WallpaperLibrary.ACTIVE_SCRIPT)
                        if(values[n]==WallpaperPreset.MATRIX_DATA)editor.putBoolean(WallpaperLiveData.CLOCK,true).putBoolean(WallpaperLiveData.BATTERY,true)
                        // Selecting a non-script procedural preset replaces the base;
                        // Matrix + data is a composable scripted preset.
                        if(values[n]!=WallpaperPreset.MATRIX_DATA)editor.remove(VideoWallpaperStore.KEY)
                        editor.apply();if(!settings&&!searching)render();d.dismiss()
                        if(values[n]==WallpaperPreset.MATRIX_DATA&&!prefs.getBoolean(WallpaperNotificationData.KEY,false))wallpaperDataMenu() else dpWallpaperMenu()
                    }.show()
                }
                4->{
                    val values=WallpaperPalette.values()
                    AlertDialog.Builder(this).setSingleChoiceItems(values.map{getString(wallpaperPaletteLabel(it))}.toTypedArray(),config.palette.ordinal){d,n->
                        prefs.edit().putString("dpWallpaperPalette",values[n].name).apply();d.dismiss();dpWallpaperMenu()
                    }.show()
                }
                5->wallpaperNumber("dpWallpaperFps",intArrayOf(5,10,15,20,30),config.fps)
                6->wallpaperNumber("dpWallpaperSpeed",intArrayOf(0,25,50,100,150,200),config.speed)
                7->wallpaperNumber("dpWallpaperIntensity",intArrayOf(0,25,50,75,100),config.intensity)
                8->{prefs.edit().putBoolean("dpWallpaperStill",!config.still).apply();dpWallpaperMenu()}
                9->editWallpaperDsl()
                10->{if(workspace.locked)return@setItems
                    if(runCatching{WallpaperLibrary(this).captureActiveScript()}.isFailure){documentMessage(R.string.backup_failed);return@setItems}
                    prefs.edit().remove("dpWallpaperDsl").remove(WallpaperLibrary.ACTIVE_SCRIPT).apply{if(config.preset==WallpaperPreset.MATRIX_DATA)putString("dpWallpaperPreset",WallpaperPreset.MATRIX.name)}.apply()
                    if(!settings&&!searching)render();dpWallpaperMenu()}
                11->solidWallpaperMenu()
                12->gifWallpaperMenu()
                13->videoWallpaperMenu()
                14->dslImagesMenu()
                15->wallpaperDataMenu()
                16->wallpaperDslHelp()
                17->savedScriptMenu()
                18->wallpaperLibraryManager()
            }
        }.setNegativeButton(android.R.string.cancel,null).show()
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
        if(workspace.locked||documentBusy){return}
        val library=WallpaperLibrary(this)
        val target=runCatching{scriptId ?: library.captureActiveScript()?.id}.getOrElse{documentMessage(R.string.backup_failed);return}
        val generation=runCatching{target?.let{library.ensureImages(it)} ?: DslImageStore.generation(this)}.getOrElse{documentMessage(R.string.backup_failed);return}
        val slots=(1..4).map{slot->getString(R.string.wallpaper_image_slot,slot)+": "+getString(
            if(DslImageStore.file(this,slot,generation).baseFile.exists())R.string.wallpaper_on else R.string.wallpaper_off)}
        val title=library.scripts().firstOrNull{it.id==target}?.name?.let{getString(R.string.wallpaper_dsl_images)+" · "+it} ?: getString(R.string.wallpaper_dsl_images)
        AlertDialog.Builder(this).setTitle(title).setItems(slots.toTypedArray()){_,i->
            val slot=i+1
            AlertDialog.Builder(this).setTitle(getString(R.string.wallpaper_image_slot,slot))
                .setItems(arrayOf(getString(R.string.wallpaper_image_import),getString(R.string.wallpaper_image_remove))){_,action->
                    if(workspace.locked){documentMessage(R.string.backup_locked);return@setItems}
                    if(action==0){
                        if(!documentBusy){pendingScriptImageId=target;pickDocument(false,817+slot,"image/*","")}
                    }else{
                        DslImageStore.remove(this,slot,generation);DslImageStore.notifyChanged(this)
                        dslImagesMenu(target)
                    }
                }.setNegativeButton(android.R.string.cancel,null).show()
        }.setNegativeButton(android.R.string.cancel,null).show()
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
        val keys=arrayOf(WallpaperLiveData.CLOCK,WallpaperLiveData.BATTERY,WallpaperNotificationData.KEY)
        val labels=arrayOf(getString(R.string.wallpaper_data_clock),getString(R.string.wallpaper_data_battery),getString(R.string.wallpaper_data_notifications))
        val checked=BooleanArray(keys.size){prefs.getBoolean(keys[it],false)}
        AlertDialog.Builder(this).setTitle(R.string.wallpaper_data_sources)
            .setMultiChoiceItems(labels,checked){_,i,on->checked[i]=on}
            .setNegativeButton(android.R.string.cancel,null)
            .setPositiveButton(android.R.string.ok){_,_->
                if(workspace.locked)return@setPositiveButton
                val editor=prefs.edit()
                keys.forEachIndexed{i,key->editor.putBoolean(key,checked[i])}
                editor.apply()
                if(!checked[2])WallpaperNotificationData.replace(null)
                if(checked[2]&&!NotificationBadges.allowed(this)){
                    AlertDialog.Builder(this).setTitle(R.string.wallpaper_data_notifications)
                        .setMessage(R.string.wallpaper_data_notice)
                        .setNegativeButton(android.R.string.cancel,null)
                        .setPositiveButton(android.R.string.ok){_,_->runCatching{startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))}}.show()
                }
                if(!settings&&!searching)render()
            }.show()
    }
    private fun wallpaperDslGuide():String=assets.open("wallpaper_dsl_help.txt").bufferedReader(Charsets.UTF_8).use{it.readText()}
    private fun copyWallpaperDslHelp(){
        val guide=runCatching{wallpaperDslGuide()}.getOrElse{documentMessage(R.string.wallpaper_dsl_invalid);return}
        val clipboard=getSystemService(android.content.ClipboardManager::class.java)
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("DPW 1 specification",guide))
        Toast.makeText(this,R.string.wallpaper_dsl_copied,Toast.LENGTH_SHORT).show()
    }
    private fun wallpaperDslHelp(){
        val guide=runCatching{wallpaperDslGuide()}.getOrElse{documentMessage(R.string.wallpaper_dsl_invalid);return}
        val text=TextView(this).apply{this.text=guide;setTextIsSelectable(true);setPadding(dp(16),dp(12),dp(16),dp(12))}
        val scroll=ScrollView(this).apply{addView(text)}
        AlertDialog.Builder(this).setTitle(R.string.wallpaper_dsl_help).setView(scroll)
            .setPositiveButton(R.string.wallpaper_dsl_copy){_,_->copyWallpaperDslHelp()}
            .setNegativeButton(android.R.string.cancel,null).show()
    }
    private fun wallpaperPreview(scene:WallpaperScene?=null,scriptId:String?=null):FrameLayout{
        val video=VideoWallpaperStore.selected(this)?.takeIf{scene!=null||DpWallpaperSettings.solid(this)==null}
        return FrameLayout(this).apply{
            if(video!=null){
                setBackgroundColor(Color.BLACK)
                addView(VideoWallpaperView(this@HomeActivity,VideoWallpaperStore.file(this@HomeActivity,video),true),FrameLayout.LayoutParams(-1,dp(300)))
                addView(View(this@HomeActivity).apply{
                    setBackgroundColor(DpWallpaperSettings.videoTint(this@HomeActivity))
                    importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
                },FrameLayout.LayoutParams(-1,dp(300)))
            }
            addView(DpWallpaperView(this@HomeActivity,scene,videoOverlay=video!=null,previewScriptId=scriptId),FrameLayout.LayoutParams(-1,dp(300)))
        }
    }
    private fun wallpaperLibraryManager(){
        if(workspace.locked||documentBusy)return
        val library=WallpaperLibrary(this)
        val stats=runCatching{library.captureActiveScript();library.scripts().size to library.videos()}.getOrElse{documentMessage(R.string.backup_failed);return}
        val scriptCount=stats.first;val videos=stats.second
        val active=library.activeScript()?.name ?: "—"
        val currentVideo=VideoWallpaperStore.selected(this)?.let{library.videoName(it)} ?: "—"
        val summary=getString(R.string.wallpaper_library_manager_summary,active,currentVideo,
            scriptCount,videos.size,android.text.format.Formatter.formatFileSize(this,library.videoBytes(videos)))
        val options=arrayOf(getString(R.string.wallpaper_library_scripts),getString(R.string.wallpaper_library_videos),
            getString(R.string.wallpaper_preview),getString(R.string.wallpaper_library_export),getString(R.string.wallpaper_library_import))
        val panel=LinearLayout(this).apply{
            orientation=LinearLayout.VERTICAL
            addView(text(summary).apply{setPadding(dp(16),dp(12),dp(16),dp(8))})
        }
        val dialog=AlertDialog.Builder(this).setTitle(R.string.wallpaper_library_manager).setView(panel)
            .setNegativeButton(android.R.string.cancel,null).create()
        options.forEachIndexed{i,label->panel.addView(Button(this).apply{
            text=label;isAllCaps=false
            setOnClickListener{
                if(workspace.locked||documentBusy)return@setOnClickListener
                dialog.dismiss()
                when(i){
                    0->savedScriptMenu()
                    1->savedVideoMenu()
                    2->AlertDialog.Builder(this@HomeActivity).setTitle(R.string.wallpaper_preview).setView(wallpaperPreview()).setPositiveButton(android.R.string.ok,null).show()
                    3->AlertDialog.Builder(this@HomeActivity).setMessage(R.string.wallpaper_library_export_notice).setNegativeButton(android.R.string.cancel,null)
                        .setPositiveButton(android.R.string.ok){_,_->pickDocument(true,825,"application/zip","dp-wallpaper-library.zip")}.show()
                    4->AlertDialog.Builder(this@HomeActivity).setMessage(R.string.wallpaper_library_import_notice).setNegativeButton(android.R.string.cancel,null)
                        .setPositiveButton(android.R.string.ok){_,_->if(!workspace.locked)pickDocument(false,826,"application/zip","")}.show()
                }
            }
        })}
        dialog.show()
    }
    private fun savedScriptMenu(){
        if(workspace.locked||documentBusy)return
        val library=WallpaperLibrary(this)
        val scripts=runCatching{library.captureActiveScript();library.scripts()}.getOrElse{documentMessage(R.string.backup_failed);return}
        val active=library.activeScript()?.id
        val byId=scripts.associateBy{it.id}
        val thumbnails=WallpaperVideoThumbnails(this,scripts.map{it.id},scripts.map{(if(it.id==active)"✓ " else "")+it.name}){id->
            library.ensureImages(id)
            WallpaperScriptThumbnails.render(applicationContext,byId.getValue(id))
        }
        val scriptDialog=AlertDialog.Builder(this).setTitle(R.string.wallpaper_library_scripts)
            .setAdapter(thumbnails){_,index->
                if(workspace.locked||documentBusy)return@setAdapter
                val script=scripts[index]
                AlertDialog.Builder(this).setTitle(script.name).setItems(arrayOf(
                    getString(R.string.wallpaper_dsl_apply),getString(R.string.wallpaper_library_edit),getString(R.string.wallpaper_library_delete),getString(R.string.wallpaper_library_duplicate),getString(R.string.wallpaper_preview),getString(R.string.wallpaper_dsl_images)
                )){_,action->
                    if(workspace.locked)return@setItems
                    when(action){
                        0->if(applySavedScript(script))savedScriptMenu()
                        1->editWallpaperDsl(script)
                        5->dslImagesMenu(script.id)
                        4->{
                            if(runCatching{library.ensureImages(script.id)}.isFailure){documentMessage(R.string.backup_failed);return@setItems}
                            val scene=runCatching{WallpaperDsl.parse(script.source)}.getOrElse{documentMessage(R.string.wallpaper_dsl_invalid);return@setItems}
                            AlertDialog.Builder(this).setTitle(script.name).setView(wallpaperPreview(scene,script.id))
                                .setNegativeButton(android.R.string.cancel,null)
                                .setPositiveButton(R.string.wallpaper_dsl_apply){_,_->if(!workspace.locked&&applySavedScript(script))savedScriptMenu()}.show()
                        }
                        3->wallpaperLibraryName(script.name+" "+getString(R.string.wallpaper_library_copy_suffix)){name->
                            library.duplicateScript(script.id,name);savedScriptMenu()
                        }
                        2->AlertDialog.Builder(this).setTitle(R.string.wallpaper_library_delete).setMessage(script.name)
                            .setNegativeButton(android.R.string.cancel,null).setPositiveButton(android.R.string.ok){_,_->
                                if(workspace.locked)return@setPositiveButton
                                if(!library.deactivate(script.id)){
                                    documentMessage(R.string.backup_failed);return@setPositiveButton
                                }
                                if(!library.deleteScript(script.id))documentMessage(R.string.backup_failed)
                                if(!settings&&!searching)render()
                                savedScriptMenu()
                            }.show()
                    }
                }.setNegativeButton(android.R.string.cancel,null).show()
            }.setNegativeButton(android.R.string.cancel,null)
            .setNeutralButton(R.string.wallpaper_library_manager){_,_->wallpaperLibraryManager()}
            .setPositiveButton(R.string.wallpaper_library_new){_,_->if(!workspace.locked)editWallpaperDsl(newScript=true)}.create()
        scriptDialog.setOnDismissListener{thumbnails.close()}
        scriptDialog.show()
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
        val name=EditText(this).apply{
            setSingleLine(true);hint=getString(R.string.wallpaper_library_name)
            filters=arrayOf(android.text.InputFilter.LengthFilter(120))
            setText(selected?.name ?: getString(R.string.wallpaper_library_new))
        }
        val edit=EditText(this).apply{
            inputType=android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            typeface=android.graphics.Typeface.MONOSPACE
            minLines=5;maxLines=10
            filters=arrayOf(android.text.InputFilter.LengthFilter(WallpaperDsl.MAX_CHARS))
            setText(selected?.source ?: if(DpWallpaperSettings.read(this@HomeActivity).preset==WallpaperPreset.MATRIX_DATA)WallpaperDsl.MATRIX_DATA_EXAMPLE else WallpaperDsl.EXAMPLE)
        }
        val editorPanel=LinearLayout(this).apply{
            orientation=LinearLayout.VERTICAL
            addView(Button(this@HomeActivity).apply{setText(R.string.wallpaper_dsl_help);setOnClickListener{wallpaperDslHelp()}})
            addView(Button(this@HomeActivity).apply{setText(R.string.wallpaper_dsl_copy);setOnClickListener{copyWallpaperDslHelp()}})
            addView(name)
            addView(edit)
        }
        val dialog=AlertDialog.Builder(this).setTitle(R.string.wallpaper_dsl).setView(editorPanel)
            .setNegativeButton(android.R.string.cancel,null).setNeutralButton(R.string.wallpaper_matrix_example,null).setPositiveButton(R.string.wallpaper_preview,null).create()
        dialog.setOnShowListener{
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener{
                AlertDialog.Builder(this).setItems(arrayOf(getString(R.string.wallpaper_matrix),getString(R.string.wallpaper_matrix_data))){_,index->
                    edit.setText(if(index==0)WallpaperDsl.MATRIX_EXAMPLE else WallpaperDsl.MATRIX_DATA_EXAMPLE)
                }.show()
            }
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{
                val source=edit.text.toString()
                val title=name.text.toString().trim()
                if(title.isEmpty()){name.error=getString(R.string.wallpaper_library_name);return@setOnClickListener}
                val scene=runCatching{WallpaperDsl.parse(source)}.getOrElse{
                    edit.error=getString(R.string.wallpaper_dsl_invalid)+": "+(it.message ?: "");return@setOnClickListener
                }
                if(selected!=null&&runCatching{library.ensureImages(selected.id)}.isFailure){documentMessage(R.string.backup_failed);return@setOnClickListener}
                // A new unsaved script has no image slots yet; never preview another entry's assets.
                val frame=wallpaperPreview(scene,selected?.id ?: DslImageStore.newGeneration())
                fun save(apply:Boolean){
                    if(workspace.locked){documentMessage(R.string.backup_locked);return}
                    val wasActive=selected!=null&&library.activeScript()?.id==selected.id
                    val item=runCatching{library.saveScript(selected?.id,title,source)}.getOrElse{documentMessage(R.string.backup_failed);return}
                    // Editing the active entry updates it; copies with identical source are independent.
                    if(apply||wasActive){
                        if(!runCatching{library.activate(item)}.getOrDefault(false)){
                            documentMessage(R.string.backup_failed);return
                        }
                        if(!settings&&!searching)render()
                    }
                    dialog.dismiss();savedScriptMenu()
                }
                AlertDialog.Builder(this).setTitle(R.string.wallpaper_preview).setView(frame)
                    .setNegativeButton(android.R.string.cancel,null)
                    .setNeutralButton(R.string.wallpaper_library_save){_,_->save(false)}
                    .setPositiveButton(R.string.wallpaper_dsl_apply){_,_->save(true)}.show()
            }
        }
        dialog.show()
    }
    private fun wallpaperNumber(key:String,values:IntArray,current:Int){
        AlertDialog.Builder(this).setSingleChoiceItems(values.map{it.toString()}.toTypedArray(),values.indexOf(current)){d,n->
            prefs.edit().putInt(key,values[n]).apply();d.dismiss();dpWallpaperMenu()
        }.show()
    }
    private fun wallpaperPresetLabel(preset:WallpaperPreset)=when(preset){
        WallpaperPreset.MATRIX->R.string.wallpaper_matrix
        WallpaperPreset.MATRIX_DATA->R.string.wallpaper_matrix_data
        WallpaperPreset.AURORA->R.string.wallpaper_aurora
        WallpaperPreset.ORBITS->R.string.wallpaper_orbits
        WallpaperPreset.WAVES->R.string.wallpaper_waves
    }
    private fun wallpaperPaletteLabel(palette:WallpaperPalette)=when(palette){
        WallpaperPalette.OCEAN->R.string.wallpaper_ocean
        WallpaperPalette.FOREST->R.string.wallpaper_forest
        WallpaperPalette.DUSK->R.string.wallpaper_dusk
        WallpaperPalette.MONO->R.string.wallpaper_mono
    }
    private fun nameDialog(initial:String="",action:(String)->Unit){
        val edit=EditText(this).apply{setText(initial)}
        AlertDialog.Builder(this).setTitle(R.string.folder_name).setView(edit).setPositiveButton(android.R.string.ok){_,_->action(edit.text.toString())}.setNegativeButton(android.R.string.cancel,null).show()
    }
    private fun emptyMenu(){
        val options=mutableListOf(getString(R.string.settings),getString(R.string.wallpaper))
        if(!workspace.locked){
            if(currentFolder==Workspace.ROOT){options.add(getString(R.string.create_folder));options.add(getString(R.string.sort_desktop_apps));options.add(getString(R.string.widgets))}
            else if(workspace.extractableApps(currentFolder).isNotEmpty())options.add(getString(R.string.extract_folder_apps))
        }
        AlertDialog.Builder(this).setItems(options.toTypedArray()){_,i->when(i){
            0->showSettings();1->wallpaper();2->if(currentFolder==Workspace.ROOT)nameDialog{if(mutate{workspace.createFolder(Workspace.newFolderId(),it,Workspace.ROOT,orientation(),capacityFor(Workspace.ROOT))})render()}else extractFolderDialog(currentFolder)
            3->if(currentFolder==Workspace.ROOT)sortDesktopDialog()
            4->if(currentFolder==Workspace.ROOT&&!workspace.locked)widgetMenu()
        }}.show()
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
        AlertDialog.Builder(this).setTitle(R.string.sort_desktop_apps)
            .setItems(arrayOf(getString(R.string.sort_by_category),getString(R.string.sort_alphabetical))){_,index->
                if(index==0){
                    AlertDialog.Builder(this).setTitle(R.string.sort_by_category).setMessage(R.string.sort_category_confirm)
                        .setPositiveButton(android.R.string.ok){_,_->
                            if(!ready){documentMessage(R.string.sort_category_unavailable);return@setPositiveButton}
                            if(mutate{workspace.sortByCategories(catalogMetadata,orientation(),batchRootCapacity(),categoryRootReservations(),sortLocale())}){
                                currentFolder=Workspace.ROOT;render()
                            }else documentMessage(R.string.sort_category_no_changes)
                        }.setNegativeButton(android.R.string.cancel,null).show()
                }else sortAlphabeticalDialog()
            }.show()
    }
    private fun sortAlphabeticalDialog(){
        if(workspace.children(Workspace.ROOT,orientation()).none{it.kind==Kind.APP}){documentMessage(R.string.no_desktop_apps);return}
        AlertDialog.Builder(this).setTitle(R.string.sort_desktop_apps)
            .setMessage(R.string.sort_desktop_confirm)
            .setPositiveButton(android.R.string.ok){_,_->
                if(mutate{workspace.sortDesktopApps(orientation(),batchRootCapacity(),sortLocale())}){
                    currentFolder=Workspace.ROOT;render()
                }else documentMessage(R.string.batch_move_failed)
            }.setNegativeButton(android.R.string.cancel,null).show()
    }
    private fun extractFolderDialog(id:String){
        if(workspace.locked)return
        val folder=workspace.get(id) ?: return
        val count=workspace.extractableApps(id).size
        if(count==0){documentMessage(R.string.no_folder_apps);return}
        AlertDialog.Builder(this).setTitle(R.string.extract_folder_apps)
            .setMessage(getString(R.string.extract_folder_confirm,label(folder),count))
            .setPositiveButton(android.R.string.ok){_,_->
                if(mutate{workspace.extractAppsToDesktop(id,orientation(),batchRootCapacity(),sortLocale())}){
                    currentFolder=Workspace.ROOT;render()
                }else documentMessage(R.string.batch_move_failed)
            }.setNegativeButton(android.R.string.cancel,null).show()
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
        val palette=intArrayOf(0xff80cbc4.toInt(),0xff90caf9.toInt(),0xffce93d8.toInt(),0xffffcc80.toInt(),0xffef9a9a.toInt())
        val options=mutableListOf(getString(R.string.folder_color),getString(R.string.folder_app_icon),getString(R.string.folder_modes),getString(R.string.folder_symbol_choose))
        val canExtract=workspace.extractableApps(e.id).isNotEmpty()
        if(canExtract)options.add(getString(R.string.extract_folder_apps))
        val panelIndex=options.size
        if(e.parent==Workspace.ROOT&&e.id!=Workspace.ARCHIVE)options.add(getString(R.string.folder_panel_size))
        AlertDialog.Builder(this).setTitle(R.string.folder_appearance).setItems(options.toTypedArray()){_,which->
            if(which==panelIndex){folderPanelSizeDialog(e.id);return@setItems}
            if(which==4&&canExtract){extractFolderDialog(e.id);return@setItems}
            if(which==3){
                val keys=FolderSymbols.keys
                val names=(listOf(getString(R.string.folder_symbol_auto))+keys.map{FolderIconDrawable.label(this,it)}).toTypedArray()
                AlertDialog.Builder(this).setItems(names){_,i->
                    if(mutate{workspace.setFolderSymbol(e.id,keys.getOrNull(i-1))})render()
                }.show();return@setItems
            }
            if(which==2){folderModeDialog(e);return@setItems}
            if(which==0){
                val names=palette.map{String.format(java.util.Locale.ROOT,"#%06X",it and 0xffffff)}.toTypedArray()
                AlertDialog.Builder(this).setItems(names){_,i->if(mutate{workspace.styleFolder(e.id,palette[i],null)})render()}.show()
            }else{
                val apps=workspace.folderApps(e.id,orientation(),true)
                AlertDialog.Builder(this).setItems(apps.map(::label).toTypedArray()){_,i->if(mutate{workspace.styleFolder(e.id,e.folderColor,apps[i].id)})render()}.show()
            }
        }.show()
    }
    internal fun startInlineFolderEdit(id:String):Boolean{
        if(workspace.locked||searching||settings||!ready||currentFolder!=Workspace.ROOT||inlineEditLayer!=null)return false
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
        inlineScrollOffset=scroll?.scrollY
        if(scroll!=null&&WindowHitBounds.visible(window.decorView,host)==null)scroll.scrollTo(0,host.top)
        fun candidate(rect:WidgetGridCell)=FolderPanelGeometry.proposed(baseline,id,o,rect.rectangle(),logical,reserved)!=null
        fun geometry():WidgetInlineGeometry?{
            if(host.parent!==content||content.width<=0)return null
            val (sx,sy)=WindowHitBounds.origin(window.decorView,surface) ?: return null
            val (x,y)=WindowHitBounds.origin(window.decorView,content) ?: return null
            val bounds=WindowHitBounds.visible(window.decorView,viewport) ?: return null
            bounds.offset(-sx,-sy)
            return WidgetInlineGeometry(x-sx,y-sy,content.width.toFloat(),bounds,logical)
        }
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
        val layer=FrameLayout(this)
        val bar=LinearLayout(this).apply{
            orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL;setBackgroundColor(0xe6203039.toInt())
        }
        val cancel=Button(this).apply{setText(android.R.string.cancel);isAllCaps=false}
        val apply=Button(this).apply{setText(R.string.widget_inline_apply);isAllCaps=false}
        val collapse=Button(this).apply{setText(R.string.folder_panel_collapse);isAllCaps=false}
        val status=TextView(this).apply{setTextColor(Color.WHITE);textSize=12f;gravity=Gravity.CENTER}
        fun describe(rect:WidgetGridCell,valid:Boolean){
            status.text=if(valid)getString(R.string.widget_grid_coordinates,rect.anchor/logical.columns+1,
                rect.anchor%logical.columns+1,rect.columns,rect.rows) else getString(R.string.widget_no_space)
            apply.isEnabled=valid
        }
        val collapseAction:()->Unit={
            // Collapse at the original position, not an uncommitted draft.
            if(!commit(initial.copy(columns=1,rows=1)))documentMessage(R.string.widget_no_space)
        }
        val editor=WidgetInlineEditorView(this,initial,true,true,::geometry,
            {delta->scroll?.scrollBy(0,delta)},remove=collapseAction){rect->
            val valid=candidate(rect);describe(rect,valid);valid
        }
        inlineEditLayer=layer;inlineEditor=editor
        inlineRootAccessibility=root.importantForAccessibility
        inlineRootFocusability=root.descendantFocusability
        inlinePreviousFocus=root.findFocus()
        root.findFocus()?.clearFocus()
        root.descendantFocusability=ViewGroup.FOCUS_BLOCK_DESCENDANTS
        root.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        editor.contentDescription=getString(R.string.folder_panel_editor_hint)+" "+getString(R.string.widget_keyboard_hint)
        layer.addView(editor,FrameLayout.LayoutParams(-1,-1))
        bar.addView(cancel,LinearLayout.LayoutParams(-2,-2))
        bar.addView(status,LinearLayout.LayoutParams(0,-2,1f))
        bar.addView(collapse,LinearLayout.LayoutParams(-2,-2))
        bar.addView(apply,LinearLayout.LayoutParams(-2,-2))
        val bounds=WindowHitBounds.visible(window.decorView,host)
        val vp=WindowHitBounds.visible(window.decorView,viewport)
        val toolbarTop=bounds!=null&&vp!=null&&bounds.centerY()>vp.centerY()
        layer.addView(bar,FrameLayout.LayoutParams(-1,-2,if(toolbarTop)Gravity.TOP else Gravity.BOTTOM).apply{
            topMargin=root.paddingTop;bottomMargin=root.paddingBottom
        })
        describe(initial,editor.valid)
        cancel.setOnClickListener{closeInlineEditor()}
        collapse.setOnClickListener{collapseAction()}
        apply.setOnClickListener{if(!editor.valid||!commit(editor.draft))documentMessage(R.string.widget_no_space)}
        surface.addView(layer,FrameLayout.LayoutParams(-1,-1))
        editor.requestFocus()
        return true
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
        val widths=(1..minOf(100,metrics.columns-e.slot(o)%metrics.columns)).toList()
        val heights=(1..minOf(100,metrics.rows-e.slot(o)/metrics.columns,12)).toList()
        if(widths.isEmpty()||heights.isEmpty()){documentMessage(R.string.widget_no_space);return}
        val container=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
        fun chooser(title:Int,values:List<Int>,initial:Int):Spinner{
            container.addView(text(getString(title)))
            return Spinner(this).apply{
                adapter=ArrayAdapter(this@HomeActivity,android.R.layout.simple_spinner_dropdown_item,values)
                setSelection(values.indexOf(initial).coerceAtLeast(0));container.addView(this)
            }
        }
        val width=chooser(R.string.folder_panel_columns,widths,state?.columns ?: 1)
        val height=chooser(R.string.folder_panel_rows,heights,state?.rows ?: 1)
        container.addView(text(getString(R.string.folder_panel_hint)))
        AlertDialog.Builder(this).setTitle(R.string.folder_panel_size).setView(container)
            .setPositiveButton(android.R.string.ok){_,_->
                if(orientation()!=o||!resizeFolderPanel(id,widths[width.selectedItemPosition],heights[height.selectedItemPosition]))documentMessage(R.string.widget_no_space)
            }.setNegativeButton(android.R.string.cancel,null).show()
    }
    private fun folderModeDialog(e:Entry){
        if(workspace.locked)return
        val current=folderAccess(e.id)
        val checked=booleanArrayOf(current.flat,current.continuous,current.row)
        val labels=arrayOf(getString(R.string.flat_folder),getString(R.string.quick_enabled),getString(R.string.quick_row))
        AlertDialog.Builder(this).setTitle(R.string.folder_modes)
            .setMultiChoiceItems(labels,checked){_,i,value->checked[i]=value}
            .setPositiveButton(android.R.string.ok){_,_->
                if(mutate{workspace.setFolderModes(e.id,FolderAccess(checked[0],checked[1],checked[2]).mask())}){
                    normalFolderOverride=null;render()
                }
            }.setNeutralButton(R.string.folder_inherit){_,_->
                if(mutate{workspace.setFolderModes(e.id,null)}){normalFolderOverride=null;render()}
            }.setNegativeButton(android.R.string.cancel,null).show()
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
            if(!loadFailed&&::root.isInitialized&&inlineEditLayer==null&&!workspace.locked&&!settings&&!searching){
                val hit=inlineWidgetHosts.entries.firstOrNull{visibleAt(it.value,ev.x,ev.y)}
                if(hit!=null){
                    val id=hit.key;val view=hit.value;val downTime=ev.downTime
                    widgetPressX=ev.x;widgetPressY=ev.y
                    widgetPress=Runnable{
                        widgetPress=null
                        if(!updateResumed||inlineWidgetHosts[id]!==view||workspace.locked||inlineEditLayer!=null)return@Runnable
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
        if(loadFailed||!::root.isInitialized||inlineEditLayer!=null)return super.dispatchTouchEvent(ev)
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
        if(inlineEditLayer!=null){closeInlineEditor();return}
        if(drag!=null||quickFolder!=null){finishGesture();return}
        if(settings&&settingsPage!=null){settingsPage=null;showSettings();return}
        if(searching||settings){render();return}
        if(currentFolder!=Workspace.ROOT){currentFolder=workspace.get(currentFolder)?.parent?:Workspace.ROOT;render()}
    }
}
