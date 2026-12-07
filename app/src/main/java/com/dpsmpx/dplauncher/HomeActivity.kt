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
    private var downX=0f; private var downY=0f
    private var downAt=0L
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
    override fun onDestroy(){ if(::launcher.isInitialized && !loadFailed) launcher.unregisterCallback(callback); worker.shutdownNow(); super.onDestroy() }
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
        if(refreshing){pending=true;return};refreshing=true
        worker.execute {
            val loaded=runCatching { launcher.getActivityList(null,Process.myUserHandle())
                .filter { it.componentName.packageName!=packageName }
                .groupBy { "app:"+it.componentName.packageName }
                .mapValues { (_,a)->a.sortedBy{it.componentName.className} } }
            runOnUiThread {
                refreshing=false
                if(isDestroyed)return@runOnUiThread
                loaded.onSuccess { next ->
                    catalog=next
                    val changed=workspace.reconcile(next.map{(id,a)->CatalogItem(id,a.first().label.toString(),category(a.first()))})
                    if(changed) persist()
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
        setContentView(root)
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
        val scroll=ScrollView(this).apply{isFillViewport=true}
        val grid=GridLayout(this).apply{columnCount=maxOf(4,resources.displayMetrics.widthPixels/dp(48))}
        val items=workspace.children(parent,orientation())
        val bySlot=items.associateBy { it.slot(orientation()) }
        val count=maxOf(grid.columnCount*2, (items.maxOfOrNull{it.slot(orientation())}?:-1)+1)
        for(i in 0 until count){
            val e=bySlot[i];val child=if(e==null) View(this) else icon(e)
            val lp=GridLayout.LayoutParams(GridLayout.spec(i/grid.columnCount),GridLayout.spec(i%grid.columnCount,1f)).apply{width=0;height=dp(48)}
            grid.addView(child,lp)
            if(e!=null){child.setOnClickListener{open(e)}; child.setOnLongClickListener{
                if(!workspace.locked) itemMenu(e); true
            }}else child.setOnLongClickListener{emptyMenu();true}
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
    private fun itemMenu(e:Entry){
        if(workspace.locked)return
        if(e.kind==Kind.FOLDER){
            AlertDialog.Builder(this).setTitle(label(e)).setItems(arrayOf(getString(R.string.rename),getString(R.string.remove))){_,i->
                if(i==0)nameDialog(label(e)){if(workspace.rename(e.id,it)){persist();render()}}
                else if(workspace.deleteFolder(e.id)){persist();render()}
            }.show()
        }else{
            val a=catalog[e.id].orEmpty()
            val opts=listOf(getString(R.string.app_info))+a.map{it.label.toString()+" · "+it.componentName.shortClassName}
            AlertDialog.Builder(this).setTitle(label(e)).setItems(opts.toTypedArray()){_,i->
                if(i==0){a.firstOrNull()?.let{launcher.startAppDetailsActivity(it.componentName,it.user,null,null)}}
                else start(a[i-1])
            }.show()
        }
    }
    override fun dispatchTouchEvent(ev:MotionEvent):Boolean{
        if(!loadFailed&&!searching&&!settings&&::root.isInitialized){
            if(ev.actionMasked==MotionEvent.ACTION_DOWN){downX=ev.rawX;downY=ev.rawY;downAt=ev.eventTime}
            if(ev.actionMasked==MotionEvent.ACTION_MOVE){
                val dx=ev.rawX-downX;val dy=ev.rawY-downY
                val pos=IntArray(2);root.getLocationOnScreen(pos)
                val top=downY>=pos[1]+root.paddingTop && downY<=pos[1]+root.paddingTop+dp(60)
                if(ev.eventTime-downAt<600 && ((top&&dy>dp(40)&&dy>kotlin.math.abs(dx)*1.5f)||(dx>dp(55)&&dx>kotlin.math.abs(dy)*1.5f))){
                    val cancel=MotionEvent.obtain(ev);cancel.action=MotionEvent.ACTION_CANCEL;super.dispatchTouchEvent(cancel);cancel.recycle()
                    if(top&&dy>dp(40)&&dy>kotlin.math.abs(dx)*1.5f)search() else showSettings()
                    return true
                }
            }
        }
        return super.dispatchTouchEvent(ev)
    }
    @Deprecated("Legacy back handler for API 30+")
    override fun onBackPressed(){
        if(loadFailed){super.onBackPressed();return}
        if(searching||settings){render();return}
        if(parent!=Workspace.ROOT){parent=workspace.get(parent)?.parent?:Workspace.ROOT;render()}
    }
}
