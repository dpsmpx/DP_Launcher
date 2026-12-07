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
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.net.Uri
import android.os.Bundle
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
    private lateinit var workspace: Workspace
    private lateinit var store: WorkspaceStore
    private lateinit var launcher: LauncherApps
    private val worker=Executors.newSingleThreadExecutor()
    private var catalog=emptyMap<String,List<LauncherActivityInfo>>()
    private var parent=Workspace.ROOT
    private var searching=false
    private var settings=false
    private var ready=false
    private var startedExternal=false
    private var loadFailed=false
    private lateinit var root: LinearLayout
    private lateinit var surface: FrameLayout
    private val cells=linkedMapOf<Int,View>()
    private var gridScroll: ScrollView?=null
    private var cellParent=Workspace.ROOT
    private val handler=Handler(Looper.getMainLooper())
    private var downX=0f; private var downY=0f
    private var downAt=0L
    private var pointer=-1
    private var downEntry:Entry?=null
    private var gestureClaimed=false
    private var tracking=false
    private var hold:Runnable?=null
    private var drag:Entry?=null
    private var quickFolder:Entry?=null
    private var expanded=false
    private var overlay:FrameLayout?=null
    private var floating:ImageView?=null
    private var hint:TextView?=null
    private var folderScroll:ScrollView?=null
    private var lastX=0f; private var lastY=0f
    private data class Target(val type:String,val id:String="",val slot:Int=-1,val activity:Int=-1)
    private val targets=linkedMapOf<View,Target>()
    private var hovered:Target?=null
    private var hoverAt=0L
    private var hoverTick:Runnable?=null
    private var highlighted:View?=null
    private var originalBackground:android.graphics.drawable.Drawable?=null
    private var refreshAfterGesture=false
    private val prefs by lazy { getSharedPreferences("ui",MODE_PRIVATE) }
    private fun dp(v:Int)=(v*resources.displayMetrics.density+.5f).toInt()
    private fun orientation()=if(resources.configuration.orientation==Configuration.ORIENTATION_LANDSCAPE) Orientation.LANDSCAPE else Orientation.PORTRAIT
    private val callback=object: LauncherApps.Callback(){
        override fun onPackageAdded(packageName:String,user:android.os.UserHandle){refresh()}
        override fun onPackageRemoved(packageName:String,user:android.os.UserHandle){refresh()}
        override fun onPackageChanged(packageName:String,user:android.os.UserHandle){refresh()}
        override fun onPackagesAvailable(packageNames:Array<out String>,user:android.os.UserHandle,replacing:Boolean){refresh()}
        override fun onPackagesUnavailable(packageNames:Array<out String>,user:android.os.UserHandle,replacing:Boolean){if(!replacing) refresh()}
    }
    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        window.setFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER,WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        launcher=getSystemService(LauncherApps::class.java)
        store=WorkspaceStore(this)
        try { workspace=store.load() } catch(e:Exception){ loadFailed=true; setContentView(TextView(this).apply{text="Workspace recovery required. Existing data was not overwritten."}); return }
        render()
        launcher.registerCallback(callback)
        refresh()
    }
    override fun onResume(){ super.onResume(); if(!loadFailed && ::workspace.isInitialized){
        if(startedExternal){startedExternal=false; parent=Workspace.ROOT; searching=false; settings=false; render()}
        if(ready) refresh()
    } }
    override fun onNewIntent(intent:Intent){super.onNewIntent(intent); if(!loadFailed){ parent=Workspace.ROOT; searching=false; settings=false; render() }}
    override fun onPause(){ clearGesture(); super.onPause() }
    override fun onDestroy(){ handler.removeCallbacksAndMessages(null); if(::launcher.isInitialized && !loadFailed) launcher.unregisterCallback(callback); worker.shutdownNow(); super.onDestroy() }
    private fun category(info:LauncherActivityInfo):String?=when(info.applicationInfo.category){
        ApplicationInfo.CATEGORY_GAME -> getString(R.string.games)
        ApplicationInfo.CATEGORY_AUDIO,ApplicationInfo.CATEGORY_VIDEO,ApplicationInfo.CATEGORY_IMAGE -> getString(R.string.media)
        ApplicationInfo.CATEGORY_SOCIAL -> getString(R.string.social)
        ApplicationInfo.CATEGORY_PRODUCTIVITY -> getString(R.string.productivity)
        ApplicationInfo.CATEGORY_MAPS -> getString(R.string.maps)
        ApplicationInfo.CATEGORY_NEWS -> getString(R.string.news)
        else -> null
    }
    private var refreshing=false
    private var pending=false
    private fun refresh(){
        if(loadFailed||isDestroyed)return
        if(tracking||drag!=null||quickFolder!=null){refreshAfterGesture=true;return}
        if(refreshing){pending=true;return};refreshing=true
        worker.execute {
            val loaded=runCatching { launcher.getActivityList(null,Process.myUserHandle())
                .filter { it.componentName.packageName!=packageName }
                .groupBy { "app:"+it.componentName.packageName }
                .mapValues { (_,a)->a.sortedBy{it.componentName.className} } }
            runOnUiThread {
                refreshing=false
                if(isDestroyed)return@runOnUiThread
                if(tracking||drag!=null||quickFolder!=null){refreshAfterGesture=true;return@runOnUiThread}
                loaded.onSuccess { next ->
                    catalog=next
                    val before=workspace.snapshot(); val wasInitialized=workspace.initialized
                    val changed=workspace.reconcile(next.map{(id,a)->CatalogItem(id,a.first().label.toString(),category(a.first()))})
                    if(changed && (before!=workspace.snapshot()||!wasInitialized)) persist()
                    ready=true
                    if(workspace.get(parent)==null && parent!=Workspace.ROOT) parent=Workspace.ROOT
                    if(!searching&&!settings) render()
                }.onFailure { Toast.makeText(this,R.string.launch_error,Toast.LENGTH_SHORT).show() }
                if(pending){pending=false;refresh()}
            }
        }
    }
    private fun persist():Boolean=try{store.save(workspace);true}catch(e:Exception){
        Toast.makeText(this,"Save failed; changes not durable",Toast.LENGTH_LONG).show();false
    }
    private fun label(e:Entry)=when(e.id){Workspace.NEW->getString(R.string.new_apps);Workspace.ARCHIVE->getString(R.string.archive);else->e.label}
    private fun resetRoot(){
        root=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setBackgroundColor(0x80202A34.toInt())
            setPadding(dp(6),dp(6),dp(6),dp(6)) }
        surface=FrameLayout(this).apply{addView(root,FrameLayout.LayoutParams(-1,-1))}
        cells.clear();gridScroll=null
        setContentView(surface)
        root.setOnApplyWindowInsetsListener { v,insets ->
            val bars=insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            val ime=insets.getInsets(WindowInsets.Type.ime())
            v.setPadding(bars.left+dp(6),bars.top+dp(6),bars.right+dp(6),maxOf(bars.bottom,ime.bottom)+dp(6))
            insets
        }
        root.requestApplyInsets()
    }
    private fun icon(e:Entry)=ImageView(this).apply {
        contentDescription=label(e); scaleType=ImageView.ScaleType.FIT_CENTER
        if(e.kind==Kind.APP) setImageDrawable(runCatching {catalog[e.id]?.firstOrNull()?.getIcon(0)}.getOrNull())
        else setImageResource(android.R.drawable.ic_menu_agenda)
        setPadding(dp(7),dp(7),dp(7),dp(7))
    }
    private fun text(s:String)=TextView(this).apply{ text=s;setTextColor(Color.WHITE);textSize=16f;gravity=Gravity.CENTER_VERTICAL;setPadding(dp(8),dp(6),dp(8),dp(6)) }
    private fun render(){
        searching=false;settings=false;resetRoot()
        if(parent!=Workspace.ROOT) root.addView(text(workspace.get(parent)?.let(::label)?: "").apply{
            setOnClickListener{parent=workspace.get(parent)?.parent?:Workspace.ROOT;render()}
        })
        if(!ready && catalog.isEmpty()){root.addView(text(getString(R.string.loading)));return}
        val scroll=ScrollView(this).apply{isFillViewport=true}; gridScroll=scroll;cellParent=parent
        val grid=GridLayout(this).apply{columnCount=maxOf(4,resources.displayMetrics.widthPixels/dp(48))}
        val items=workspace.children(parent,orientation())
        val bySlot=items.associateBy { it.slot(orientation()) }
        val last=(items.maxOfOrNull{it.slot(orientation())}?:-1)+1
        val count=maxOf(grid.columnCount*2,((last+grid.columnCount-1)/grid.columnCount+1)*grid.columnCount)
        for(i in 0 until count){
            val e=bySlot[i];val child=if(e==null) View(this) else icon(e)
            val lp=GridLayout.LayoutParams(GridLayout.spec(i/grid.columnCount),GridLayout.spec(i%grid.columnCount,1f)).apply{width=0;height=dp(48)}
            grid.addView(child,lp);cells[i]=child
            if(e!=null){child.setOnClickListener{open(e)}}else child.setOnLongClickListener{emptyMenu();true}
        }
        grid.setOnLongClickListener{emptyMenu();true}
        scroll.addView(grid);root.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
    }
    private fun open(e:Entry){
        if(e.kind==Kind.FOLDER){parent=e.id;render();return}
        val info=catalog[e.id]?.firstOrNull() ?: return
        start(info)
    }
    private fun start(info:LauncherActivityInfo){
        try{
            (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(root.windowToken,0)
            startedExternal=true;launcher.startMainActivity(info.componentName,info.user,null,null)
        }catch(e:Exception){startedExternal=false;Toast.makeText(this,R.string.launch_error,Toast.LENGTH_SHORT).show()}
    }
    private fun history():List<String>{
        val a=runCatching{JSONArray(prefs.getString("history","[]"))}.getOrDefault(JSONArray())
        return (0 until a.length()).map{a.optString(it)}.filter{it.isNotBlank()}
    }
    private fun remember(q:String){if(q.isBlank())return
        prefs.edit().putString("history",JSONArray((listOf(q)+history().filter{it!=q}).take(30)).toString()).apply()
    }
    private fun search(){
        searching=true;settings=false;resetRoot()
        val field=EditText(this).apply {hint=getString(R.string.search_hint);isSingleLine=true;setTextColor(Color.WHITE)}
        root.addView(field,LinearLayout.LayoutParams(-1,-2))
        val results=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
        root.addView(ScrollView(this).apply{addView(results)},LinearLayout.LayoutParams(-1,0,1f))
        fun update(q:String){
            results.removeAllViews()
            if(q.isBlank()) history().filter { workspace.search(it).isNotEmpty() }.forEach { h ->
                results.addView(text(h).apply{setOnClickListener{field.setText(h);field.setSelection(h.length)}})
            } else workspace.search(q).forEach { e ->
                val row=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
                row.addView(icon(e),LinearLayout.LayoutParams(dp(42),dp(42)))
                row.addView(text(label(e)),LinearLayout.LayoutParams(0,-2,1f))
                row.setOnClickListener{remember(q.trim());open(e)};results.addView(row)
            }
        }
        field.addTextChangedListener(object:TextWatcher{
            override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){}
            override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){update(s.toString())}
            override fun afterTextChanged(s:Editable?){}
        })
        update("");field.requestFocus();field.post{(getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(field,InputMethodManager.SHOW_IMPLICIT)}
    }
    private fun button(label:Int,action:()->Unit){root.addView(Button(this).apply{text=getString(label);setOnClickListener{action()}})}
    private fun toggle(label:Int,checked:Boolean,action:(Boolean)->Unit){root.addView(Switch(this).apply{text=getString(label);isChecked=checked;setOnCheckedChangeListener{_,v->action(v)}})}
    private fun showSettings(){
        settings=true;searching=false;resetRoot()
        root.addView(text(getString(R.string.settings)))
        toggle(R.string.locked,workspace.locked){workspace.locked=it;persist();showSettings()}
        toggle(R.string.show_new,workspace.showNew){workspace.setNewVisible(it);persist();showSettings()}
        toggle(R.string.search_hidden,workspace.includeHidden){workspace.includeHidden=it;persist()}
        toggle(R.string.quick_enabled,prefs.getBoolean("quickEnabled",true)){prefs.edit().putBoolean("quickEnabled",it).apply()}
        toggle(R.string.quick_descendants,prefs.getBoolean("quickDescendants",true)){prefs.edit().putBoolean("quickDescendants",it).apply()}
        button(R.string.open_new){parent=Workspace.NEW;render()}
        button(R.string.open_archive){parent=Workspace.ARCHIVE;render()}
        button(R.string.default_home){
            val roles=getSystemService(RoleManager::class.java)
            if(roles.isRoleAvailable(RoleManager.ROLE_HOME)&&!roles.isRoleHeld(RoleManager.ROLE_HOME)) startActivity(roles.createRequestRoleIntent(RoleManager.ROLE_HOME))
            else startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        }
        button(R.string.wallpaper){wallpaper()}
        button(R.string.collision){
            AlertDialog.Builder(this).setSingleChoiceItems(arrayOf(getString(R.string.swap),getString(R.string.append),getString(R.string.shift)),workspace.collision.ordinal){d,i->
                if(!workspace.locked){workspace.collision=Collision.values()[i];persist()};d.dismiss()
            }.setNegativeButton(android.R.string.cancel,null).show()
        }
    }
    private fun wallpaper(){runCatching{startActivity(Intent(Intent.ACTION_SET_WALLPAPER))}}
    private fun nameDialog(initial:String="",action:(String)->Unit){
        val edit=EditText(this).apply{setText(initial)}
        AlertDialog.Builder(this).setTitle(R.string.folder_name).setView(edit).setPositiveButton(android.R.string.ok){_,_->action(edit.text.toString())}.setNegativeButton(android.R.string.cancel,null).show()
    }
    private fun emptyMenu(){
        val options=mutableListOf(getString(R.string.settings),getString(R.string.wallpaper))
        if(!workspace.locked) options.add(getString(R.string.create_folder))
        AlertDialog.Builder(this).setItems(options.toTypedArray()){_,i->when(i){
            0->showSettings();1->wallpaper();2->nameDialog{if(workspace.createFolder(Workspace.newFolderId(),it,parent)){persist();render()}}
        }}.show()
    }
    private fun rounded(color:Int, stroke:Int=0):GradientDrawable=GradientDrawable().apply {
        setColor(color);cornerRadius=dp(8).toFloat();if(stroke!=0)setStroke(dp(2),stroke)
    }
    private fun visibleAt(v:View,x:Float,y:Float):Boolean{
        if(!v.isShown||v.width==0||v.height==0)return false
        val local=Rect()
        if(!v.getLocalVisibleRect(local))return false
        val loc=IntArray(2);v.getLocationOnScreen(loc)
        return x>=loc[0]+local.left&&x<loc[0]+local.right&&y>=loc[1]+local.top&&y<loc[1]+local.bottom
    }
    private fun cellAt(x:Float,y:Float):Int?=cells.entries.firstOrNull{visibleAt(it.value,x,y)}?.key
    private fun entryAt(x:Float,y:Float):Entry?{
        val slot=cellAt(x,y)?:return null
        return workspace.children(cellParent,orientation()).firstOrNull{it.slot(orientation())==slot}
    }
    private fun cancelChild(){
        val t=SystemClock.uptimeMillis()
        val ev=MotionEvent.obtain(downAt.coerceAtMost(t),t,MotionEvent.ACTION_CANCEL,downX,downY,0)
        super.dispatchTouchEvent(ev);ev.recycle()
    }
    private fun cancelHold(){hold?.let{handler.removeCallbacks(it)};hold=null}
    private fun clearHighlight(){
        highlighted?.background=originalBackground
        highlighted=null;originalBackground=null
    }
    private fun clearGesture(){
        cancelHold();hoverTick?.let{handler.removeCallbacks(it)};hoverTick=null
        clearHighlight()
        overlay?.let{if(::surface.isInitialized)surface.removeView(it)}
        overlay=null;floating=null;hint=null;folderScroll=null;targets.clear()
        drag=null;quickFolder=null;hovered=null;downEntry=null;expanded=false
        tracking=false;gestureClaimed=false;pointer=-1
    }
    private fun finishGesture(){
        clearGesture()
        if(refreshAfterGesture){refreshAfterGesture=false;refresh()}
    }
    private fun overlayFrame():FrameLayout{
        val layer=FrameLayout(this)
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
            catalog[source.id].orEmpty().drop(1).forEachIndexed{i,a->
                left.addView(targetRow(a.label.toString()+" · "+a.componentName.shortClassName,Target("activity",source.id,activity=i+1)))
            }
        }else if(source.id!=Workspace.NEW&&source.id!=Workspace.ARCHIVE){
            left.addView(targetRow(getString(R.string.rename),Target("rename",source.id)))
        }
        layer.addView(ScrollView(this).apply{addView(left)},FrameLayout.LayoutParams(width,dp(220),Gravity.START or Gravity.CENTER_VERTICAL).apply{leftMargin=root.paddingLeft})
        floating?.bringToFront()
    }
    private fun targetAt(x:Float,y:Float):Pair<View?,Target?>{
        targets.entries.firstOrNull{visibleAt(it.key,x,y)}?.let{return it.key to it.value}
        val slot=cellAt(x,y)?:return null to null
        val e=workspace.children(cellParent,orientation()).firstOrNull{it.slot(orientation())==slot}
        return cells[slot] to Target("cell",e?.id.orEmpty(),slot)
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
        if(target.type=="info")return getString(R.string.app_info)
        if(target.type=="activity")return getString(R.string.launch_activity)
        return getString(when(actionFor(target,SystemClock.uptimeMillis())){
            DropAction.NONE->R.string.cancel_move;DropAction.MOVE->R.string.move_here
            DropAction.CREATE_FOLDER->R.string.create_folder;DropAction.INTO_FOLDER->R.string.move_here
            DropAction.SWAP->R.string.swap;DropAction.APPEND_DISPLACED->R.string.append;DropAction.SHIFT->R.string.shift
        })
    }
    private fun scheduleHover(){
        hoverTick?.let{handler.removeCallbacks(it)}
        hoverTick=Runnable{
            if(drag!=null){
                // Keep hover time advancing even when the finger is stationary.
                val sc=folderScroll
                if(sc!=null&&visibleAt(sc,lastX,lastY)){
                    val loc=IntArray(2);sc.getLocationOnScreen(loc)
                    val edge=dp(30)
                    if(lastY<loc[1]+edge)sc.scrollBy(0,-dp(24))
                    else if(lastY>loc[1]+sc.height-edge)sc.scrollBy(0,dp(24))
                }
                updateDrag(lastX,lastY,false);scheduleHover()
            }
        }.also{handler.postDelayed(it,60)}
    }
    private fun updateDrag(x:Float,y:Float,reschedule:Boolean=true){
        lastX=x;lastY=y
        val pos=IntArray(2);surface.getLocationOnScreen(pos)
        floating?.apply{translationX=x-pos[0]-width.coerceAtLeast(dp(54))/2f;translationY=y-pos[1]-dp(60)}
        val (view,target)=targetAt(x,y)
        if(target!=hovered||view!==highlighted){
            clearHighlight();hovered=target;hoverAt=SystemClock.uptimeMillis()
            if(view!=null){highlighted=view;originalBackground=view.background;view.background=rounded(0x8879BFC6.toInt(),0xFFD4F7FF.toInt())}
        }
        hint?.text=preview(target)
        if(reschedule)scheduleHover()
    }
    private fun mutate(block:()->Boolean):Boolean{
        val before=workspace.snapshot();val newVisible=workspace.showNew;val init=workspace.initialized
        if(!block())return false
        if(persist())return true
        workspace.restore(before,init);workspace.showNew=newVisible;return false
    }
    private fun commitDrop(e:Entry,target:Target?,action:DropAction){
        if(target==null||workspace.locked||workspace.get(e.id)==null){render();return}
        var ok=true
        when(target.type){
            "folder"->ok=mutate{workspace.moveInto(e.id,target.id)}
            "cell"->ok=when(action){
                DropAction.NONE->true
                DropAction.CREATE_FOLDER->mutate{workspace.mergeApps(e.id,target.id,Workspace.newFolderId(),getString(R.string.create_folder))}
                DropAction.INTO_FOLDER->mutate{workspace.moveInto(e.id,target.id)}
                else->mutate{workspace.place(e.id,cellParent,target.slot,orientation())}
            }
            "rename"->{render();nameDialog(label(e)){if(mutate{workspace.rename(e.id,it)})render()};return}
            "info"->{render();catalog[e.id]?.firstOrNull()?.let{runCatching{launcher.startAppDetailsActivity(it.componentName,it.user,null,null)}};return}
            "activity"->{render();catalog[e.id]?.getOrNull(target.activity)?.let(::start);return}
            "remove"->{
                if(e.kind==Kind.FOLDER)ok=mutate{workspace.deleteFolder(e.id)}
                else{
                    render()
                    val info=catalog[e.id]?.firstOrNull()
                    if(info!=null)runCatching{startActivity(Intent(Intent.ACTION_DELETE,Uri.fromParts("package",info.componentName.packageName,null)))}
                        .onFailure{Toast.makeText(this,R.string.launch_error,Toast.LENGTH_SHORT).show()}
                    return
                }
            }
        }
        if(!ok)Toast.makeText(this,R.string.cancel_move,Toast.LENGTH_SHORT).show()
        render()
    }
    private fun beginQuick(folder:Entry){
        cancelHold();cancelChild();gestureClaimed=true;quickFolder=folder
        val layer=overlayFrame()
        val panel=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setBackground(rounded(0xDD263543.toInt()))}
        panel.addView(text(label(folder)))
        val grid=GridLayout(this).apply{columnCount=5}
        val entries=workspace.folderApps(folder.id,orientation(),prefs.getBoolean("quickDescendants",true))
        entries.forEachIndexed{i,e->
            val v=icon(e);targets[v]=Target("quick",e.id)
            grid.addView(v,GridLayout.LayoutParams(GridLayout.spec(i/5),GridLayout.spec(i%5,1f)).apply{width=0;height=dp(54)})
        }
        panel.addView(ScrollView(this).apply{addView(grid)},LinearLayout.LayoutParams(-1,0,1f))
        layer.addView(panel,FrameLayout.LayoutParams(-1,(surface.height*.65f).toInt(),Gravity.TOP).apply{
            topMargin=root.paddingTop+dp(6);leftMargin=root.paddingLeft+dp(6);rightMargin=root.paddingRight+dp(6)
        })
    }
    private fun updateQuick(x:Float,y:Float){
        val pair=targets.entries.firstOrNull{visibleAt(it.key,x,y)}
        if(pair?.key!==highlighted){
            clearHighlight();hovered=pair?.value
            pair?.key?.let{highlighted=it;originalBackground=it.background;it.background=rounded(0x9979BFC6.toInt(),0xFFD4F7FF.toInt())}
        }
    }
    override fun dispatchTouchEvent(ev:MotionEvent):Boolean{
        if(loadFailed||!::root.isInitialized)return super.dispatchTouchEvent(ev)
        if(ev.actionMasked==MotionEvent.ACTION_DOWN){
            clearGesture()
            if(searching||settings||!ready)return super.dispatchTouchEvent(ev)
            tracking=true;pointer=ev.getPointerId(0);downX=ev.rawX;downY=ev.rawY
            lastX=downX;lastY=downY;downAt=ev.downTime;downEntry=entryAt(downX,downY)
            val e=downEntry
            if(e!=null&&!workspace.locked){
                hold=Runnable{if(tracking&&!gestureClaimed)beginDrag(e,false)}.also{handler.postDelayed(it,DropPlan.HOLD_MS)}
            }
            return super.dispatchTouchEvent(ev)
        }
        if(!tracking)return super.dispatchTouchEvent(ev)
        if(ev.actionMasked==MotionEvent.ACTION_POINTER_DOWN||ev.actionMasked==MotionEvent.ACTION_CANCEL){
            val claimed=gestureClaimed
            finishGesture()
            return if(claimed)true else super.dispatchTouchEvent(ev)
        }
        if(ev.findPointerIndex(pointer)<0){finishGesture();return true}
        val x=ev.rawX;val y=ev.rawY
        if(ev.actionMasked==MotionEvent.ACTION_MOVE){
            lastX=x;lastY=y
            if(drag!=null){
                if(!expanded&&x-downX< -dp(35)&&kotlin.math.abs(x-downX)>kotlin.math.abs(y-downY)*1.25f)showDragActions()
                updateDrag(x,y);return true
            }
            if(quickFolder!=null){updateQuick(x,y);return true}
            if(gestureClaimed)return true
            val dx=x-downX;val dy=y-downY
            val slop=ViewConfiguration.get(this).scaledTouchSlop
            if(kotlin.math.abs(dx)>slop||kotlin.math.abs(dy)>slop)cancelHold()
            val pos=IntArray(2);root.getLocationOnScreen(pos)
            val top=downY>=pos[1]+root.paddingTop&&downY<=pos[1]+root.paddingTop+dp(60)
            val e=downEntry
            when{
                e!=null&&!workspace.locked&&dx< -dp(26)&&-dx>kotlin.math.abs(dy)*1.35f->{beginDrag(e,true);return true}
                e?.kind==Kind.FOLDER&&prefs.getBoolean("quickEnabled",true)&&dy< -dp(26)&&-dy>kotlin.math.abs(dx)*1.35f->{beginQuick(e);updateQuick(x,y);return true}
                parent==Workspace.ROOT&&top&&dy>dp(40)&&dy>kotlin.math.abs(dx)*1.5f->{cancelChild();gestureClaimed=true;search();return true}
                parent==Workspace.ROOT&&dx>dp(55)&&dx>kotlin.math.abs(dy)*1.5f->{cancelChild();gestureClaimed=true;showSettings();return true}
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
    @Deprecated("Legacy back handler for API 30+")
    override fun onBackPressed(){
        if(loadFailed){super.onBackPressed();return}
        if(drag!=null||quickFolder!=null){finishGesture();return}
        if(searching||settings){render();return}
        if(parent!=Workspace.ROOT){parent=workspace.get(parent)?.parent?:Workspace.ROOT;render()}
    }
}
