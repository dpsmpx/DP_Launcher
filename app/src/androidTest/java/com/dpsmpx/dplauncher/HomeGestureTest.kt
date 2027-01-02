// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Intent
import android.app.UiAutomation
import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.ListView
import com.dpsmpx.dplauncher.core.Workspace
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.GridView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Fresh disposable emulator, no clearing or seeding of real user files. */
@RunWith(AndroidJUnit4::class)
class HomeGestureTest{
    // Exercise the real Activity dispatch and Android View hierarchy without cross-UID
    // InputManager injection. System navigation arbitration is a separate device test.
    private fun dispatch(activity:HomeActivity,event:MotionEvent){
        val inst=InstrumentationRegistry.getInstrumentation()
        try{
            inst.runOnMainSync{
                activity.dispatchTouchEvent(event)
            }
        }finally{event.recycle()}
    }
    private data class Cell(val slot:Int,val x:Float,val y:Float)
    private data class DragFixture(val source:Cell,val destination:Cell?,val down:Long)
    // Use real laid-out cell geometry in the Activity's window coordinate space.
    // AbsListView's recycled child flags and child screen locations are not a
    // reliable readiness signal; the current parent's actual layout is.
    private fun visibleCell(decor:View,grid:GridView,index:Int):Cell?{
        if(!decor.isAttachedToWindow||!grid.isAttachedToWindow||!grid.isLaidOut||grid.isLayoutRequested)return null
        val child=grid.getChildAt(index) ?: return null
        if(child.parent!==grid||child.width<=0||child.height<=0)return null
        val rect=WindowHitBounds.visible(decor,child) ?: return null
        if(rect.width()<2||rect.height()<2)return null
        val x=rect.centerX();val y=rect.centerY()
        // Independently verify that Android's grid recognizes the chosen cell.
        val (gx,gy)=WindowHitBounds.origin(decor,grid) ?: return null
        val slot=grid.firstVisiblePosition+index
        if(grid.pointToPosition((x-gx).toInt(),(y-gy).toInt())!=slot)return null
        return Cell(slot,x,y)
    }
    private fun beginFolderHold(activity:HomeActivity,needDestination:Boolean):DragFixture{
        val inst=InstrumentationRegistry.getInstrumentation()
        val ctx=inst.targetContext
        val label=ctx.getString(R.string.folder_accessibility,ctx.getString(R.string.new_apps))
        val deadline=SystemClock.uptimeMillis()+15000L
        var result:DragFixture?=null
        var detail="Grid not ready"
        while(result==null&&SystemClock.uptimeMillis()<deadline){
            inst.waitForIdleSync()
            inst.runOnMainSync{
                val decor=activity.window.decorView
                val grid=find(decor,GridView::class.java)
                if(grid!=null){
                    var source:Cell?=null;var destination:Cell?=null
                    detail="attached=${grid.isAttachedToWindow} laidOut=${grid.isLaidOut} requested=${grid.isLayoutRequested} children=${grid.childCount} grid=${WindowHitBounds.visible(decor,grid)}"
                    val sample=mutableListOf<String>()
                    for(i in 0 until grid.childCount){
                        val child=grid.getChildAt(i)
                        if(i<3||child.contentDescription==label)sample.add("i=$i label=${child.contentDescription} pos=(${child.left},${child.top}) size=${child.width}x${child.height} bounds=${WindowHitBounds.visible(decor,child)}")
                        val cell=visibleCell(decor,grid,i) ?: continue
                        if(child.contentDescription==label)source=cell
                        if(child.contentDescription==ctx.getString(R.string.empty_cell)&&i>=grid.numColumns&&i<grid.childCount-grid.numColumns){
                            // Keep away from both the automatic edge-scroll zone and
                            // the immediate leftward expanded-drag gesture.
                            destination=cell
                        }
                    }
                    detail+=" source=$source dest=$destination sample=$sample"
                    val src=source
                    val dst=destination
                    if(src!=null&&(!needDestination||dst!=null)){
                        val down=SystemClock.uptimeMillis()
                        val e=MotionEvent.obtain(down,down,MotionEvent.ACTION_DOWN,src.x,src.y,0)
                        e.source=android.view.InputDevice.SOURCE_TOUCHSCREEN
                        try{activity.dispatchTouchEvent(e)}finally{e.recycle()}
                        result=DragFixture(src,dst,down)
                    }
                }
            }
            if(result==null)SystemClock.sleep(50)
        }
        return requireNotNull(result){"No attached, laid-out New folder and required target: $detail"}
    }
    private fun awaitDrag(activity:HomeActivity){
        val inst=InstrumentationRegistry.getInstrumentation()
        val deadline=SystemClock.uptimeMillis()+2000L
        var state=""
        var active=false
        do{
            inst.runOnMainSync{
                active=activity.findViewById<View>(R.id.gesture_overlay)!=null
                state=activity.gestureStateForTest()
            }
            if(active)return
            SystemClock.sleep(25)
        }while(SystemClock.uptimeMillis()<deadline)
        fail("Long press activates drag; $state")
    }
    private fun <T:View> find(root:View,type:Class<T>):T?{
        if(type.isInstance(root))return type.cast(root)
        if(root is ViewGroup)for(i in 0 until root.childCount)find(root.getChildAt(i),type)?.let{return it}
        return null
    }
    private fun findText(root:View,value:String):android.widget.TextView?{
        if(root is android.widget.TextView&&root.text.toString()==value)return root
        if(root is ViewGroup)for(i in 0 until root.childCount)findText(root.getChildAt(i),value)?.let{return it}
        return null
    }
    @Test fun videoAndScriptStayAttachedAcrossFolderAndHomeNavigation(){
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("dpDisposable")=="true")
        val inst=InstrumentationRegistry.getInstrumentation()
        val ctx=inst.targetContext
        val prefs=DpWallpaperSettings.prefs(ctx)
        val keys=listOf(VideoWallpaperStore.KEY,"dpWallpaperInside","dpWallpaperSolid","dpWallpaperStill",
            "dpWallpaperSpeed","dpWallpaperDsl","dpWallpaperIntensity","fixedDesktop","flatFolder")
        val old=prefs.all.filterKeys{it in keys}
        val id=VideoWallpaperStore.stage(ctx,VideoWallpaperTest().fixture().inputStream()).first
        var activity:HomeActivity?=null
        try{
            check(prefs.edit().putString(VideoWallpaperStore.KEY,id).putBoolean("dpWallpaperInside",true)
                .remove("dpWallpaperSolid").putBoolean("dpWallpaperStill",false)
                .putInt("dpWallpaperSpeed",100).putInt("dpWallpaperIntensity",50)
                .putString("dpWallpaperDsl",com.dpsmpx.dplauncher.core.WallpaperDsl.MATRIX_DATA_EXAMPLE)
                .putBoolean("fixedDesktop",false).putBoolean("flatFolder",false).commit())
            val home=inst.startActivitySync(Intent(ctx,HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as HomeActivity
            activity=home
            var player:VideoWallpaperView?=null
            var script:DpWallpaperView?=null
            var grid:GridView?=null
            var cell:View?=null
            val label=ctx.getString(R.string.folder_accessibility,ctx.getString(R.string.new_apps))
            val deadline=SystemClock.uptimeMillis()+15000L
            while(SystemClock.uptimeMillis()<deadline){
                var ready=false
                inst.runOnMainSync{
                    val decor=home.window.decorView
                    player=find(decor,VideoWallpaperView::class.java)
                    script=find(decor,DpWallpaperView::class.java)
                    grid=find(decor,GridView::class.java)
                    cell=grid?.let{g->(0 until g.childCount).map{g.getChildAt(it)}.firstOrNull{it.contentDescription==label}}
                    ready=player!=null&&script!=null&&cell!=null&&player!!.alpha==1f
                }
                if(ready)break
                SystemClock.sleep(50)
            }
            var originalCreations=0
            inst.runOnMainSync{
                val v=requireNotNull(player);val scene=requireNotNull(script)
                assertEquals(1f,v.alpha,0f)
                val g=requireNotNull(grid);val item=requireNotNull(cell)
                val creations=v.playerCreations;originalCreations=creations
                assertTrue(creations>0)
                val slot=g.getPositionForView(item)
                assertTrue(slot>=0)
                assertTrue(g.performItemClick(item,slot,slot.toLong()))
                assertSame(v,find(home.window.decorView,VideoWallpaperView::class.java))
                assertSame(scene,find(home.window.decorView,DpWallpaperView::class.java))
                assertTrue(v.isAttachedToWindow);assertTrue(scene.isAttachedToWindow)
                assertEquals(creations,v.playerCreations)
                inst.callActivityOnNewIntent(home,Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
                assertSame(v,find(home.window.decorView,VideoWallpaperView::class.java))
                assertSame(scene,find(home.window.decorView,DpWallpaperView::class.java))
                assertEquals(creations,v.playerCreations)
                assertEquals(1f,v.alpha,0f)
                assertTrue(v.hasCurrentFrame)
                v.setHomeVisible(false)
                assertTrue(v.hasDecoder)
                v.setHomeVisible(true)
                assertEquals(originalCreations,v.playerCreations)
                v.setHomeVisible(false)
            }
            // Exercise the real idle timeout without blocking the UI thread.
            val releaseDeadline=SystemClock.uptimeMillis()+12000L
            var released=false
            while(SystemClock.uptimeMillis()<releaseDeadline){
                inst.runOnMainSync{released=!requireNotNull(player).hasDecoder}
                if(released)break
                SystemClock.sleep(100)
            }
            assertTrue("Covered video must release its decoder",released)
            inst.runOnMainSync{
                val v=requireNotNull(player)
                assertTrue(v.isAttachedToWindow);assertFalse(v.hasCurrentFrame)
                v.setHomeVisible(true)
            }
            val resumeDeadline=SystemClock.uptimeMillis()+12000L
            var resumed=false
            while(SystemClock.uptimeMillis()<resumeDeadline){
                inst.runOnMainSync{
                    val v=requireNotNull(player)
                    resumed=v.hasDecoder&&v.hasCurrentFrame&&v.alpha==1f
                }
                if(resumed)break
                SystemClock.sleep(100)
            }
            assertTrue("Released decoder must render again",resumed)
            WindowFrameProbe(home.window,"video_matrix").use{
                // Real Window render callbacks while both wallpaper layers are active.
                SystemClock.sleep(1500)
            }
            inst.runOnMainSync{
                val v=requireNotNull(player)
                assertEquals(originalCreations+1,v.playerCreations)
                assertSame(v,find(home.window.decorView,VideoWallpaperView::class.java))
                assertSame(script,find(home.window.decorView,DpWallpaperView::class.java))
            }
        }finally{
            inst.runOnMainSync{activity?.finish()}
            inst.waitForIdleSync()
            check(prefs.edit().apply{
                for(k in keys){remove(k);when(val value=old[k]){
                    is String->putString(k,value)
                    is Boolean->putBoolean(k,value)
                    is Int->putInt(k,value)
                }}
            }.commit())
            VideoWallpaperStore.delete(ctx,id)
        }
    }
    @Test fun largeFontCommandSearchKeepsFieldAndResultAccessible(){
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("dpDisposable")=="true")
        assertTrue(Build.HARDWARE in listOf("ranchu","goldfish")||Build.FINGERPRINT.startsWith("generic"))
        val inst=InstrumentationRegistry.getInstrumentation()
        val ctx=inst.targetContext
        val automation=inst.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
        fun shell(command:String)=android.os.ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command))
            .bufferedReader().use{it.readText().trim()}
        val oldScale=shell("settings --user current get system font_scale")
        val prefs=ctx.getSharedPreferences("contact_search",android.content.Context.MODE_PRIVATE)
        val oldMode=prefs.getString("mode",null)
        val store=WorkspaceStore(ctx)
        val original=store.load()
        val fixture=store.decodeWorkspace(store.encodeWorkspace(original))
        val name="DpLargeFontShortcut"
        assertTrue(fixture.createWeb(name,"https://large-font.example.test/"))
        assertTrue(fixture.createFolder(Workspace.newFolderId(),name,Workspace.ROOT))
        try{
            store.save(fixture)
            check(prefs.edit().putString("mode","SHORTCUTS").commit())
            shell("settings --user current put system font_scale 2.0")
            val deadline=SystemClock.uptimeMillis()+10000
            while(ctx.resources.configuration.fontScale<1.9f&&SystemClock.uptimeMillis()<deadline)SystemClock.sleep(100)
            exercise(false){home->
                inst.runOnMainSync{
                    assertTrue("Real system font scale must be applied",home.resources.configuration.fontScale>=1.9f)
                    val field=home.findViewById<EditText>(R.id.search_query)
                    field.setText(name)
                }
                val end=SystemClock.uptimeMillis()+10000
                var ready=false
                do{
                    inst.waitForIdleSync()
                    inst.runOnMainSync{
                        val prefix=home.findViewById<Button>(R.id.search_mode)
                        val field=home.findViewById<EditText>(R.id.search_query)
                        val results=home.findViewById<ListView>(R.id.search_results)
                        val parent=prefix.parent as android.widget.LinearLayout
                        val row=results.getChildAt(0) as? ViewGroup
                        if(field.width>0&&row!=null&&row.childCount==2&&row.height>0){
                            assertEquals(android.widget.LinearLayout.VERTICAL,parent.orientation)
                            val input=field.parent as android.widget.LinearLayout
                            assertTrue("Input and clear control occupy available width",input.width>=parent.width-2)
                            assertTrue("Input retains usable width",field.width>0&&field.width<input.width)
                            assertTrue("Prefix must have an accessible name",!prefix.contentDescription.isNullOrBlank())
                            assertEquals(1,results.adapter.count)
                            assertEquals(name,(row.getChildAt(1) as android.widget.TextView).text.toString())
                            assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO,row.getChildAt(0).importantForAccessibility)
                            recordMaterialExample(home.findViewById(android.R.id.content),"search-large")
                            ready=true
                        }
                    }
                    if(!ready)SystemClock.sleep(80)
                }while(!ready&&SystemClock.uptimeMillis()<end)
                assertTrue("Large-font command and result must be laid out",ready)
            }
        }finally{
            store.save(original)
            if(oldMode==null)prefs.edit().remove("mode").commit() else prefs.edit().putString("mode",oldMode).commit()
            if(oldScale=="null"||oldScale.isEmpty())shell("settings --user current delete system font_scale")
            else if(oldScale.toFloatOrNull()!=null)shell("settings --user current put system font_scale "+oldScale)
        }
    }
    /** A real LauncherApps callback changes the primary drawable while the
     * package ID stays stable: equal labels and then a distinct label. No explicit rescan. */
    @Test fun installedFixtureUpdatesVisibleSearchIconWithoutChangingRow(){
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("dpCatalogFixture")=="true")
        assertEquals("true",InstrumentationRegistry.getArguments().getString("dpDisposable"))
        assertTrue(Build.HARDWARE in listOf("ranchu","goldfish")||Build.FINGERPRINT.startsWith("generic"))
        assertEquals(android.os.UserHandle.getUserHandleForUid(0),android.os.Process.myUserHandle())
        val inst=InstrumentationRegistry.getInstrumentation()
        val ctx=inst.targetContext
        val pkg="com.dpsmpx.dplauncher.qacatalog"
        val pm=ctx.packageManager
        val alpha=android.content.ComponentName(pkg,"$pkg.Alpha")
        val beta=android.content.ComponentName(pkg,"$pkg.Beta")
        val initial=pm.getComponentEnabledSetting(alpha)
        assertEquals(initial,pm.getComponentEnabledSetting(beta))
        assertEquals(android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,initial)
        val launcher=ctx.getSystemService(android.content.pm.LauncherApps::class.java)
        val activities=launcher.getActivityList(pkg,android.os.Process.myUserHandle()).sortedBy{it.componentName.className}
        assertEquals(listOf("$pkg.Alpha","$pkg.Beta","$pkg.Gamma"),activities.map{it.componentName.className})
        assertNotEquals(activities[0].label.toString(),activities[2].label.toString())
        assertEquals(activities[0].label.toString(),activities[1].label.toString())
        assertTrue((activities[0].applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_TEST_ONLY)!=0)
        fun pixels(drawable:android.graphics.drawable.Drawable):IntArray{
            val bitmap=android.graphics.Bitmap.createBitmap(48,48,android.graphics.Bitmap.Config.ARGB_8888)
            val bounds=android.graphics.Rect(drawable.bounds)
            try{
                drawable.setBounds(0,0,48,48)
                drawable.draw(android.graphics.Canvas(bitmap))
                return IntArray(48*48).also{bitmap.getPixels(it,0,48,0,0,48,48)}
            }finally{drawable.bounds=bounds;bitmap.recycle()}
        }
        val alphaPixels=pixels(activities[0].getIcon(0))
        val betaPixels=pixels(activities[1].getIcon(0))
        val gammaPixels=pixels(activities[2].getIcon(0))
        assertFalse(betaPixels.contentEquals(gammaPixels))
        assertFalse("Fixture aliases must have different drawable pixels",alphaPixels.contentEquals(betaPixels))
        fun change(state:Int,second:Boolean=false){
            val action=if(second)"SET_BETA_STATE" else "SET_ALPHA_STATE"
            val component=if(second)beta else alpha
            val output=android.os.ParcelFileDescriptor.AutoCloseInputStream(inst.uiAutomation.executeShellCommand(
                "am broadcast --user 0 -a $pkg.$action -n $pkg/.CatalogControlReceiver -f 0x20 --ei state $state"))
                .bufferedReader().use{it.readText().trim()}
            assertEquals("Actual PM state: $output",state,pm.getComponentEnabledSetting(component))
            assertTrue("Fixture acknowledgement: $output",output.contains("result=-1")&&output.contains("state=$state"))
        }
        val searchPrefs=ctx.getSharedPreferences("contact_search",android.content.Context.MODE_PRIVATE)
        val ui=ctx.getSharedPreferences("ui",android.content.Context.MODE_PRIVATE)
        val oldMode=searchPrefs.getString("mode",null)
        val oldPack=ui.getString("iconPack",null)
        val oldOverrides=ui.getString("iconOverrides",null)
        val store=WorkspaceStore(ctx)
        val original=store.load()
        try{
            check(searchPrefs.edit().putString("mode","APPS").commit())
            check(ui.edit().putString("iconPack","").putString("iconOverrides","{}").commit())
            exercise(false){home->
                val query="DP Catalog"
                lateinit var field:EditText
                lateinit var results:ListView
                inst.runOnMainSync{
                    field=home.findViewById(R.id.search_query)
                    results=home.findViewById(R.id.search_results)
                    field.setText(query)
                }
                fun awaitIcon(expected:IntArray,expectedLabel:String,phase:String):com.dpsmpx.dplauncher.core.Entry{
                    val deadline=SystemClock.uptimeMillis()+20000L
                    var detail=""
                    var matched:com.dpsmpx.dplauncher.core.Entry?=null
                    do{
                        inst.runOnMainSync{
                            val list=home.findViewById<ListView>(R.id.search_results)
                            assertSame("Search must remain open",results,list)
                            assertEquals(query,field.text.toString())
                            val row=list?.getChildAt(0) as? ViewGroup
                            val icon=row?.getChildAt(0) as? android.widget.ImageView
                            val label=(row?.getChildAt(1) as? android.widget.TextView)?.text?.toString()
                            val current=list?.adapter?.takeIf{it.count==1}?.getItem(0) as? SearchRow.App
                            detail="count=${list?.adapter?.count} label=$label visible=${icon?.isShown} entry=${current?.entry}"
                            if(current!=null&&icon?.drawable!=null&&icon.isShown&&label==expectedLabel&&
                                pixels(icon.drawable).contentEquals(expected)){
                                assertEquals(com.dpsmpx.dplauncher.core.ProfileIdentity.PERSONAL+pkg,current.entry.id)
                                assertEquals(expectedLabel,current.entry.label)
                                matched=current.entry
                            }
                        }
                        matched?.let{return it}
                        SystemClock.sleep(80)
                    }while(SystemClock.uptimeMillis()<deadline)
                    throw AssertionError("Search icon/label did not reach $phase after real catalog event: $detail")
                }
                val sharedLabel=activities[0].label.toString()
                val alternateLabel=activities[2].label.toString()
                val originalEntry=awaitIcon(alphaPixels,sharedLabel,"initial Alpha")
                val start=SystemClock.elapsedRealtime()
                change(android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
                assertEquals(originalEntry,awaitIcon(betaPixels,sharedLabel,"disabled Alpha / Beta"))
                val disableMs=SystemClock.elapsedRealtime()-start
                val renameStart=SystemClock.elapsedRealtime()
                change(android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED,second=true)
                val renamed=awaitIcon(gammaPixels,alternateLabel,"disabled Beta / Gamma")
                assertEquals("Label change must preserve placement and state",originalEntry.copy(label=alternateLabel),renamed)
                val renameMs=SystemClock.elapsedRealtime()-renameStart
                val restoreBeta=SystemClock.elapsedRealtime()
                change(initial,second=true)
                assertEquals(originalEntry,awaitIcon(betaPixels,sharedLabel,"restored Beta"))
                val renameRestoreMs=SystemClock.elapsedRealtime()-restoreBeta
                val restore=SystemClock.elapsedRealtime()
                change(initial)
                assertEquals(originalEntry,awaitIcon(alphaPixels,sharedLabel,"restored Alpha"))
                android.util.Log.i("DPLauncherRealCatalog","fixture_search_icon=passed disable_ms=$disableMs restore_ms=${SystemClock.elapsedRealtime()-restore}")
                android.util.Log.i("DPLauncherRealCatalog","fixture_live_search=passed disable_ms=$renameMs restore_ms=$renameRestoreMs")
            }
        }finally{
            try{
                try{if(pm.getComponentEnabledSetting(beta)!=initial)change(initial,second=true)}
                finally{if(pm.getComponentEnabledSetting(alpha)!=initial)change(initial)}
            }
            finally{
                store.save(original)
                check(searchPrefs.edit().apply{if(oldMode==null)remove("mode")else putString("mode",oldMode)}.commit())
                check(ui.edit().apply{
                    if(oldPack==null)remove("iconPack")else putString("iconPack",oldPack)
                    if(oldOverrides==null)remove("iconOverrides")else putString("iconOverrides",oldOverrides)
                }.commit())
            }
        }
    }
    /** Installed packages, not synthetic workspace entries. The outer host
     * harness owns the APK lifecycle and runs this only in the installed phase. */
    @Test fun installedCatalogSearchScale(){
        val args=InstrumentationRegistry.getArguments()
        org.junit.Assume.assumeTrue(args.getString("dpCatalogScalePhase")=="ui")
        assertEquals("true",args.getString("dpDisposable"))
        assertTrue(Build.HARDWARE in listOf("ranchu","goldfish")||Build.FINGERPRINT.startsWith("generic"))
        assertEquals(android.os.UserHandle.getUserHandleForUid(0),android.os.Process.myUserHandle())
        val count=requireNotNull(args.getString("dpCatalogScaleCount")).toInt()
        assertTrue(count in setOf(50,200,500,2000))
        val runId=requireNotNull(args.getString("dpCatalogScaleRunId"))
        assertTrue(runId.matches(Regex("[a-zA-Z0-9]{1,64}")))
        val inst=InstrumentationRegistry.getInstrumentation()
        val ctx=inst.targetContext
        val pkgPrefix="com.dpsmpx.dplauncher.qascale."
        val idPrefix=com.dpsmpx.dplauncher.core.ProfileIdentity.PERSONAL+pkgPrefix
        val expected=(1..count).map{idPrefix+"p"+it.toString().padStart(4,'0')}.toSet()
        val prefs=ctx.getSharedPreferences("contact_search",android.content.Context.MODE_PRIVATE)
        val oldMode=prefs.getString("mode",null)
        val store=WorkspaceStore(ctx)
        val original=store.load()
        try{
            check(prefs.edit().putString("mode","APPS").commit())
            exercise(false){home->
                lateinit var field:EditText
                lateinit var list:ListView
                var broadUs=0L
                inst.runOnMainSync{
                    val loading=requireNotNull(home.loadingFrameForTest()){"Missing first HOME pre-draw"}
                    android.util.Log.i("DPLauncherCatalogScale",
                        "run_id=$runId phase=loading fixture_packages=$count $loading")
                    field=home.findViewById(R.id.search_query)
                    list=home.findViewById(R.id.search_results)
                    val start=SystemClock.elapsedRealtimeNanos()
                    field.setText("DP Scale")
                    broadUs=(SystemClock.elapsedRealtimeNanos()-start)/1000
                }
                fun await(message:String,condition:()->Boolean){
                    val deadline=SystemClock.uptimeMillis()+30000L
                    do{
                        var ready=false
                        inst.runOnMainSync{ready=condition()}
                        if(ready)return
                        SystemClock.sleep(80)
                    }while(SystemClock.uptimeMillis()<deadline)
                    throw AssertionError(message)
                }
                fun exactRows():Boolean{
                    val adapter=list.adapter?:return false
                    if(adapter.count!=count)return false
                    val ids=(0 until adapter.count).map{index->
                        (adapter.getItem(index) as? SearchRow.App)?.entry?.id
                    }
                    return ids.toSet()==expected
                }
                val readyStart=SystemClock.elapsedRealtime()
                await("Installed search must contain every fixture exactly once"){
                    exactRows()&&list.isLaidOut&&!list.isLayoutRequested&&list.childCount in 1 until count
                }
                val broadReadyMs=SystemClock.elapsedRealtime()-readyStart
                var warmUs=0L
                inst.runOnMainSync{
                    field.setText("")
                    val start=SystemClock.elapsedRealtimeNanos()
                    field.setText("DP Scale")
                    warmUs=(SystemClock.elapsedRealtimeNanos()-start)/1000
                }
                await("Repeated broad search must retain all installed entries"){
                    exactRows()&&list.isLaidOut&&!list.isLayoutRequested
                }
                var lastId=""
                var lastLabel=""
                var scrollUs=0L
                var attached=0
                var lastRequest=0L
                inst.runOnMainSync{
                    val last=list.adapter.getItem(count-1) as SearchRow.App
                    lastId=last.entry.id
                    lastLabel=last.entry.label
                    val start=SystemClock.elapsedRealtimeNanos()
                    list.setSelectionFromTop(count-1,0)
                    scrollUs=(SystemClock.elapsedRealtimeNanos()-start)/1000
                    lastRequest=SystemClock.uptimeMillis()
                }
                await("Last installed result must be bound with a bounded view count"){
                    val idx=count-1-list.firstVisiblePosition
                    val child=if(idx in 0 until list.childCount)list.getChildAt(idx)else null
                    attached=list.childCount
                    val ready=list.lastVisiblePosition==count-1&&attached in 1 until count&&
                        child!=null&&findText(child,lastLabel)!=null
                    val now=SystemClock.uptimeMillis()
                    if(!ready&&list.adapter.count==count&&!list.isLayoutRequested&&now-lastRequest>=500L){
                        list.setSelectionFromTop(count-1,0);lastRequest=now
                    }
                    ready
                }
                var narrowUs=0L
                inst.runOnMainSync{
                    val start=SystemClock.elapsedRealtimeNanos()
                    field.setText(lastLabel)
                    narrowUs=(SystemClock.elapsedRealtimeNanos()-start)/1000
                }
                await("Exact fixture label must resolve to the original installed package"){
                    list.adapter.count==1&&(list.adapter.getItem(0) as? SearchRow.App)?.entry?.id==lastId
                }
                // Alternate two settled real queries. Record five repetitions of
                // each, not a population p95. No observer stays attached between requests.
                fun measuredQuery(query:String,kind:String,sample:Int,expectedRows:()->Boolean){
                    var requestNs=0L
                    var matchingNs=-1L
                    var projectionNs=-1L
                    var publicationNs=-1L
                    var callbacks=0
                    inst.runOnMainSync{
                        home.searchPhaseObserverForTest={m,p,r->
                            callbacks++;matchingNs=m;projectionNs=p;publicationNs=r
                        }
                        try{
                            val start=SystemClock.elapsedRealtimeNanos()
                            field.setText(query)
                            requestNs=SystemClock.elapsedRealtimeNanos()-start
                        }finally{home.searchPhaseObserverForTest=null}
                        assertEquals("Exactly one synchronous search update",1,callbacks)
                        assertTrue(matchingNs>=0&&projectionNs>=0&&publicationNs>=0)
                        assertTrue("Measured subphases must fit the request",
                            matchingNs+projectionNs+publicationNs<=requestNs)
                    }
                    val waitStart=SystemClock.elapsedRealtime()
                    await("Settled $kind sample $sample"){
                        expectedRows()&&list.isLaidOut&&!list.isLayoutRequested&&list.childCount>0
                    }
                    val readyMs=SystemClock.elapsedRealtime()-waitStart
                    android.util.Log.i("DPLauncherCatalogScale",
                        "run_id=$runId phase=ui_sample fixture_packages=$count kind=$kind sample=$sample "+
                            "request_us=${requestNs/1000} match_us=${matchingNs/1000} "+
                            "projection_us=${projectionNs/1000} publish_us=${publicationNs/1000} "+
                            "ready_wait_ms=$readyMs")
                }
                repeat(5){index->
                    measuredQuery("DP Scale","broad",index+1,::exactRows)
                    measuredQuery(lastLabel,"narrow",index+1){
                        list.adapter.count==1&&(list.adapter.getItem(0) as? SearchRow.App)?.entry?.id==lastId
                    }
                }
                android.util.Log.i("DPLauncherCatalogScale",
                    "run_id=$runId phase=ui fixture_packages=$count broad_request_us=$broadUs "+
                        "broad_ready_wait_ms=$broadReadyMs warm_request_us=$warmUs scroll_request_us=$scrollUs "+
                        "narrow_request_us=$narrowUs attached=$attached last_bound=true "+
                        "process_pss_kib=${android.os.Debug.getPss()}")
                // Real package-state transitions while the same search is open.
                // Only fixed, verified test-only packages belonging to this run.
                val targets=(1..8).map{pkgPrefix+"p"+it.toString().padStart(4,'0')}.toSet()
                val pm=ctx.packageManager
                val defaultState=android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
                val disabledState=android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER
                for(pkg in targets){
                    val info=pm.getApplicationInfo(pkg,android.content.pm.PackageManager.MATCH_DISABLED_COMPONENTS)
                    assertTrue((info.flags and android.content.pm.ApplicationInfo.FLAG_TEST_ONLY)!=0)
                    assertEquals(defaultState,pm.getApplicationEnabledSetting(pkg))
                }
                fun shellState(packages:Set<String>,restore:Boolean){
                    if(packages.isEmpty())return
                    assertTrue(targets.containsAll(packages))
                    val action=if(restore)"default-state" else "disable-user"
                    val expectedState=if(restore)defaultState else disabledState
                    val expectedName=if(restore)"default" else "disabled-user"
                    // UiAutomation executes an argv command, not shell syntax.
                    // One command per fixed package; keep transitions close
                    // together and verify each actual PM acknowledgement.
                    var failure:Throwable?=null
                    for(pkg in packages.sorted()){
                        try{
                            val output=android.os.ParcelFileDescriptor.AutoCloseInputStream(
                                inst.uiAutomation.executeShellCommand("pm $action --user 0 $pkg")).bufferedReader().use{it.readText()}
                            android.util.Log.i("DPLauncherCatalogScale",
                                "run_id=$runId phase=event_command kind=$action package=$pkg output=${output.trim().replace('\n',' ')}")
                            assertTrue("Package manager must acknowledge $pkg: $output",
                                output.lineSequence().any{it.trim()=="Package $pkg new state: $expectedName"})
                            assertEquals("Package state $pkg",expectedState,pm.getApplicationEnabledSetting(pkg))
                        }catch(error:Throwable){
                            val prior=failure
                            if(prior==null)failure=error else prior.addSuppressed(error)
                            if(!restore)break
                        }
                    }
                    failure?.let{throw it}
                    for(pkg in packages)assertEquals(expectedState,pm.getApplicationEnabledSetting(pkg))
                }
                fun idsAre(wanted:Set<String>):Boolean{
                    val adapter=list.adapter?:return false
                    if(adapter.count!=wanted.size)return false
                    return (0 until adapter.count).map{(adapter.getItem(it) as? SearchRow.App)?.entry?.id}.toSet()==wanted
                }
                fun transition(restore:Boolean,wanted:Set<String>,reference:Boolean){
                    val trace=CatalogRefreshTrace(targets)
                    inst.runOnMainSync{
                        assertTrue(home.catalogSettledForTest())
                        home.immediateCatalogReferenceForTest=reference
                        home.catalogRefreshTraceForTest=trace
                    }
                    val started=SystemClock.elapsedRealtime()
                    try{
                        shellState(targets,restore)
                        await("Real package burst reaches exact open search and settled catalog"){
                            field.text.toString()=="DP Scale"&&idsAre(wanted)&&home.catalogSettledForTest()&&
                                trace.snapshot().observed==targets
                        }
                        lateinit var measured:CatalogRefreshTrace.Snapshot
                        inst.runOnMainSync{measured=trace.snapshot()}
                        assertEquals(targets,measured.observed)
                        assertTrue(measured.callbacks>0&&measured.scans>0&&measured.published>0)
                        assertTrue(measured.eligible<=measured.callbacks&&measured.merged<=measured.eligible)
                        assertEquals(measured.attempts,measured.published+measured.discarded)
                        assertEquals(measured.attempts,measured.scans+measured.preScanSkipped)
                        assertTrue(measured.preScanSkipped<=measured.earlyAborted)
                        assertTrue(measured.cpuSamples<=measured.attempts)
                        assertTrue(measured.workerCpuNs>=0&&measured.workerWallNs>=0)
                        assertTrue(measured.metadataStarted<=measured.scans)
                        assertTrue(measured.metadataCompleted<=measured.metadataStarted)
                        assertTrue(measured.published<=measured.metadataCompleted)
                        assertTrue(measured.earlyAborted<=measured.discarded)
                        if(reference)assertEquals("Immediate reference must not merge scheduled events",0L,measured.merged)
                        android.util.Log.i("DPLauncherCatalogScale",
                            "run_id=$runId phase=event_burst fixture_packages=$count mode=${if(reference)"immediate" else "batched"} kind=${if(restore)"restore" else "disable"} "+
                                "changed_packages=${targets.size} callbacks=${measured.callbacks} eligible=${measured.eligible} "+
                                "merged=${measured.merged} scans=${measured.scans} published=${measured.published} "+
                                "discarded=${measured.discarded} metadata_started=${measured.metadataStarted} "+
                                "metadata_completed=${measured.metadataCompleted} early_aborted=${measured.earlyAborted} "+
                                "attempts=${measured.attempts} pre_scan_skipped=${measured.preScanSkipped} "+
                                "cpu_samples=${measured.cpuSamples} worker_cpu_us=${measured.workerCpuNs/1000} "+
                                "worker_wall_us=${measured.workerWallNs/1000} elapsed_ms=${SystemClock.elapsedRealtime()-started}")
                    }finally{inst.runOnMainSync{home.catalogRefreshTraceForTest=null;home.immediateCatalogReferenceForTest=false}}
                }
                inst.runOnMainSync{field.setText("DP Scale")}
                await("Initial full fixture search and catalog settled"){exactRows()&&home.catalogSettledForTest()}
                var primaryFailure:Throwable?=null
                try{
                    val reduced=expected-targets.map{com.dpsmpx.dplauncher.core.ProfileIdentity.PERSONAL+it}.toSet()
                    // Counterbalance order across the API matrix. Both modes
                    // use the same eight packages and exactly the same checks.
                    for(reference in if(Build.VERSION.SDK_INT>=35)listOf(false,true)else listOf(true,false)){
                        transition(false,reduced,reference)
                        transition(true,expected,reference)
                    }
                }catch(error:Throwable){
                    primaryFailure=error
                    throw error
                }finally{
                    // Restore every changed fixture, preserving the original
                    // test failure if cleanup itself also fails.
                    try{
                        val remaining=targets.filter{pm.getApplicationEnabledSetting(it)!=defaultState}.toSet()
                        shellState(remaining,true)
                    }catch(cleanupError:Throwable){
                        val originalError=primaryFailure
                        if(originalError!=null)originalError.addSuppressed(cleanupError)else throw cleanupError
                    }
                }
            }
        }finally{
            store.save(original)
            check(prefs.edit().apply{if(oldMode==null)remove("mode")else putString("mode",oldMode)}.commit())
        }
    }

    /** Building a row through adapter.getView does not establish that the
     * user can actually see it after the asynchronous layout and IME resize. */
    private fun awaitVisibleWebTitle(list:ListView,title:String){
        val inst=InstrumentationRegistry.getInstrumentation()
        val deadline=SystemClock.uptimeMillis()+10000
        var position=""
        do{
            inst.waitForIdleSync()
            var visible=false
            inst.runOnMainSync{
                val index=(0 until list.count).indexOfFirst{
                    (list.adapter.getItem(it) as? SearchRow.EmbeddedResult)?.hit?.title==title
                }
                val row=list.getChildAt(index-list.firstVisiblePosition) as? ViewGroup
                val label=row?.getChildAt(0) as? android.widget.TextView
                position="target=$index first=${list.firstVisiblePosition} last=${list.lastVisiblePosition}"
                visible=index>=0&&row!=null&&label!=null&&label.text.toString()==title&&
                    label.isShown&&label.height>0&&row.top+label.top>=0&&row.top+label.bottom<=list.height
            }
            if(visible)return
            SystemClock.sleep(80)
        }while(SystemClock.uptimeMillis()<deadline)
        fail("Missing visible result $title ($position)")
    }

    @Test fun explicitEmbeddedWebSearchShowsNativeRowsWithoutTypingRequests(){
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("dpDisposable")=="true")
        val inst=InstrumentationRegistry.getInstrumentation()
        val ctx=inst.targetContext
        val prefs=ctx.getSharedPreferences("contact_search",android.content.Context.MODE_PRIVATE)
        val oldMode=prefs.getString("mode",null)
        val oldEndpoint=prefs.getString("embeddedWebEndpoint",null)
        val calls=java.util.concurrent.atomic.AtomicInteger()
        try{
            check(prefs.edit().putString("mode","WEB").putString("embeddedWebEndpoint","https://search.example.test/search").commit())
            exercise(false){home->
                val field=home.findViewById<EditText>(R.id.search_query)
                val list=home.findViewById<ListView>(R.id.search_results)
                inst.runOnMainSync{
                    home.embeddedWebClientForTest={endpoint,query,_,page,_->
                        assertEquals(1,page)
                        assertEquals("https://search.example.test/search",endpoint)
                        assertEquals("DP online example",query)
                        calls.incrementAndGet()
                        com.dpsmpx.dplauncher.core.EmbeddedSearchResponse(
                            listOf(com.dpsmpx.dplauncher.core.EmbeddedWebHit("Native result","https://example.test/article","Plain snippet")),
                            calls.get()==1,listOf(com.dpsmpx.dplauncher.core.EmbeddedRefinement("different query",true)))
                    }
                    field.setText("DP online example")
                }
                SystemClock.sleep(300)
                assertEquals(0,calls.get())
                inst.runOnMainSync{
                    val index=(0 until list.adapter.count).first{list.adapter.getItem(it)===SearchRow.EmbeddedAction}
                    assertTrue(list.performItemClick(android.view.View(home),index,list.adapter.getItemId(index)))
                }
                val deadline=SystemClock.uptimeMillis()+10000
                var received=false
                do{
                    inst.runOnMainSync{
                        received=(0 until list.adapter.count).any{
                            (list.adapter.getItem(it) as? SearchRow.EmbeddedResult)?.hit?.title=="Native result"
                        }
                    }
                    if(!received)SystemClock.sleep(80)
                }while(!received&&SystemClock.uptimeMillis()<deadline)
                assertTrue("Native web result",received)
                awaitVisibleWebTitle(list,"Native result")
                assertEquals(1,calls.get())
                inst.runOnMainSync{
                    assertTrue((0 until list.adapter.count).any{list.adapter.getItem(it) is SearchRow.Web})
                    val resultIndex=(0 until list.adapter.count).first{list.adapter.getItem(it) is SearchRow.EmbeddedResult}
                    val native=list.adapter.getView(resultIndex,null,list) as android.widget.LinearLayout
                    assertEquals("Native result",(native.getChildAt(0) as android.widget.TextView).text.toString())
                    assertEquals("example.test",(native.getChildAt(1) as android.widget.TextView).text.toString())
                    assertEquals("Plain snippet",(native.getChildAt(2) as android.widget.TextView).text.toString())
                    val recycled=list.adapter.getView(resultIndex,native,list)
                    assertSame(native,recycled)
                    recordMaterialExample(home.findViewById(android.R.id.content),"search-web")
                    home.refreshSearchResults()
                    assertTrue((0 until list.adapter.count).any{list.adapter.getItem(it) is SearchRow.EmbeddedResult})
                    val warningIndex=(0 until list.adapter.count).first{
                        (list.adapter.getItem(it) as? SearchRow.EmbeddedStatus)?.state==com.dpsmpx.dplauncher.core.EmbeddedSearchSession.State.PARTIAL_RESULTS
                    }
                    assertTrue(warningIndex>resultIndex)
                    val refreshIndex=(0 until list.adapter.count).first{list.adapter.getItem(it)===SearchRow.EmbeddedAction}
                    assertTrue(refreshIndex>resultIndex)
                    assertTrue(list.performItemClick(android.view.View(home),refreshIndex,list.adapter.getItemId(refreshIndex)))
                }
                val refreshDeadline=SystemClock.uptimeMillis()+10000
                var refreshed=false
                do{
                    inst.runOnMainSync{
                        refreshed=calls.get()==2&&(0 until list.adapter.count).any{list.adapter.getItem(it) is SearchRow.EmbeddedResult}
                    }
                    if(!refreshed)SystemClock.sleep(80)
                }while(!refreshed&&SystemClock.uptimeMillis()<refreshDeadline)
                assertTrue("Explicit repeat returns results",refreshed)
                inst.runOnMainSync{
                    assertFalse((0 until list.adapter.count).any{
                        (list.adapter.getItem(it) as? SearchRow.EmbeddedStatus)?.state==com.dpsmpx.dplauncher.core.EmbeddedSearchSession.State.PARTIAL_RESULTS
                    })
                    val index=(0 until list.adapter.count).first{list.adapter.getItem(it) is SearchRow.EmbeddedRefine}
                    assertTrue(list.performItemClick(android.view.View(home),index,list.adapter.getItemId(index)))
                    assertEquals("different query",field.text.toString())
                    assertEquals(field.length(),field.selectionStart)
                    assertFalse((0 until list.adapter.count).any{
                        list.adapter.getItem(it) is SearchRow.EmbeddedResult||list.adapter.getItem(it) is SearchRow.EmbeddedRefine
                    })
                }
                SystemClock.sleep(300)
                assertEquals(2,calls.get())
                val started=java.util.concurrent.CountDownLatch(1)
                val stopped=java.util.concurrent.CountDownLatch(1)
                inst.runOnMainSync{
                    home.embeddedWebClientForTest={_,_,_,page,_->
                        assertEquals(1,page)
                        started.countDown()
                        try{java.util.concurrent.CountDownLatch(1).await(10,java.util.concurrent.TimeUnit.SECONDS)}
                        catch(_:InterruptedException){}
                        finally{stopped.countDown()}
                        com.dpsmpx.dplauncher.core.EmbeddedSearchResponse(listOf(com.dpsmpx.dplauncher.core.EmbeddedWebHit("Cancelled result","https://example.test/old","Must not appear")),true)
                    }
                    val index=(0 until list.adapter.count).first{list.adapter.getItem(it)===SearchRow.EmbeddedAction}
                    assertTrue(list.performItemClick(android.view.View(home),index,list.adapter.getItemId(index)))
                }
                assertTrue(started.await(5,java.util.concurrent.TimeUnit.SECONDS))
                inst.runOnMainSync{
                    val index=(0 until list.adapter.count).first{list.adapter.getItem(it)===SearchRow.EmbeddedCancel}
                    assertTrue(list.performItemClick(android.view.View(home),index,list.adapter.getItemId(index)))
                    assertEquals("different query",field.text.toString())
                    assertTrue((0 until list.adapter.count).any{list.adapter.getItem(it)===SearchRow.EmbeddedAction})
                    home.embeddedWebClientForTest={_,_,_,_,_->throw EmbeddedWebSearch.Forbidden()}
                }
                assertTrue(stopped.await(5,java.util.concurrent.TimeUnit.SECONDS))
                inst.runOnMainSync{
                    val index=(0 until list.adapter.count).first{list.adapter.getItem(it)===SearchRow.EmbeddedAction}
                    assertTrue(list.performItemClick(android.view.View(home),index,list.adapter.getItemId(index)))
                }
                val errorDeadline=SystemClock.uptimeMillis()+10000
                var forbidden=false
                do{
                    inst.runOnMainSync{
                        forbidden=(0 until list.adapter.count).any{
                            (list.adapter.getItem(it) as? SearchRow.EmbeddedStatus)?.state==com.dpsmpx.dplauncher.core.EmbeddedSearchSession.State.FORBIDDEN
                        }
                        assertFalse((0 until list.adapter.count).any{list.adapter.getItem(it) is SearchRow.EmbeddedResult})
                    }
                    if(!forbidden)SystemClock.sleep(80)
                }while(!forbidden&&SystemClock.uptimeMillis()<errorDeadline)
                assertTrue("Server error is visible",forbidden)
                inst.runOnMainSync{
                    assertTrue((0 until list.adapter.count).any{list.adapter.getItem(it) is SearchRow.Web})
                    assertTrue((0 until list.adapter.count).any{list.adapter.getItem(it)===SearchRow.EmbeddedAction})
                    home.embeddedWebClientForTest=null
                }
            }
        }finally{
            check(prefs.edit().apply{
                if(oldMode==null)remove("mode")else putString("mode",oldMode)
                if(oldEndpoint==null)remove("embeddedWebEndpoint")else putString("embeddedWebEndpoint",oldEndpoint)
            }.commit())
        }
    }
    @Test fun explicitEmbeddedPagesRetainRowsOnFailureAndDeduplicate(){
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("dpDisposable")=="true")
        val inst=InstrumentationRegistry.getInstrumentation()
        val ctx=inst.targetContext
        val prefs=ctx.getSharedPreferences("contact_search",android.content.Context.MODE_PRIVATE)
        val oldMode=prefs.getString("mode",null)
        val oldEndpoint=prefs.getString("embeddedWebEndpoint",null)
        val pages=java.util.concurrent.CopyOnWriteArrayList<Int>()
        val oldVisibility=prefs.all["embeddedWebVisible"] as? Boolean
        val oldCategory=prefs.getString("embeddedWebCategory",null)
        val oldPeriod=prefs.getString("embeddedWebPeriod",null)
        val oldSafe=prefs.getString("embeddedWebSafeSearch",null)
        try{
            check(prefs.edit().putString("mode","WEB").putString("embeddedWebEndpoint","https://search.example.test/search")
                .remove("embeddedWebVisible")
                .putString("embeddedWebPeriod","MONTH").putString("embeddedWebSafeSearch","STRICT").putString("embeddedWebCategory","NEWS").commit())
            exercise(false){home->
                val field=home.findViewById<EditText>(R.id.search_query)
                val list=home.findViewById<ListView>(R.id.search_results)
                fun click(predicate:(Any?)->Boolean){
                    inst.runOnMainSync{
                        val index=(0 until list.adapter.count).first{predicate(list.adapter.getItem(it))}
                        assertTrue(list.performItemClick(android.view.View(home),index,list.adapter.getItemId(index)))
                    }
                }
                fun awaitRows(expected:Int,retry:Boolean=false,end:Boolean=false){
                    val deadline=SystemClock.uptimeMillis()+10000
                    var ready=false
                    do{
                        inst.runOnMainSync{
                            val items=(0 until list.adapter.count).map{list.adapter.getItem(it)}
                            ready=items.count{it is SearchRow.EmbeddedResult}==expected&&
                                (if(end)items.any{it===SearchRow.EmbeddedPageEnd}
                                 else items.any{it is SearchRow.EmbeddedMore&&it.retry==retry})
                        }
                        if(!ready)SystemClock.sleep(80)
                    }while(!ready&&SystemClock.uptimeMillis()<deadline)
                    assertTrue("Expected rows=$expected retry=$retry end=$end",ready)
                }
                val hit=com.dpsmpx.dplauncher.core.EmbeddedWebHit("Page one","https://example.test/first","")
                val next=com.dpsmpx.dplauncher.core.EmbeddedWebHit("Page two","https://example.test/second","")
                inst.runOnMainSync{
                    home.embeddedWebClientForTest={_,query,_,page,options->
                        assertEquals("pagination fixture",query)
                        assertEquals(com.dpsmpx.dplauncher.core.EmbeddedPeriod.MONTH,options.period)
                        assertEquals(com.dpsmpx.dplauncher.core.EmbeddedSafeSearch.STRICT,options.safeSearch)
                        assertEquals(com.dpsmpx.dplauncher.core.EmbeddedCategory.NEWS,options.category)
                        pages.add(page)
                        val hits=when(page){
                            1->listOf(hit)
                            2->if(pages.count{it==2}==1)throw EmbeddedWebSearch.Limited()else listOf(hit,next)
                            3->listOf(hit,next)
                            else->error("Unexpected page")
                        }
                        com.dpsmpx.dplauncher.core.EmbeddedSearchResponse(hits,partial=page==3&&pages.count{it==3}==1)
                    }
                    field.setText("pagination fixture")
                }
                click{it===SearchRow.EmbeddedAction}
                awaitRows(1)
                SystemClock.sleep(300);assertEquals(listOf(1),pages.toList())
                click{it is SearchRow.EmbeddedMore}
                awaitRows(1,retry=true)
                inst.runOnMainSync{
                    val i=(0 until list.adapter.count).single{list.adapter.getItem(it) is SearchRow.EmbeddedMore}
                    assertEquals(2,(list.adapter.getItem(i) as SearchRow.EmbeddedMore).page)
                    assertEquals(ctx.getString(R.string.search_embedded_page_retry,2,5),
                        (list.adapter.getView(i,null,list) as android.widget.TextView).text.toString())
                }
                click{it is SearchRow.EmbeddedMore&&it.retry}
                awaitRows(2)
                awaitVisibleWebTitle(list,"Page two")
                click{it is SearchRow.EmbeddedMore}
                awaitRows(2,retry=true)
                inst.runOnMainSync{
                    val items=(0 until list.adapter.count).map{list.adapter.getItem(it)}
                    val status=items.filterIsInstance<SearchRow.EmbeddedStatus>().single{it.page}
                    assertEquals(com.dpsmpx.dplauncher.core.EmbeddedSearchSession.State.PARTIAL_EMPTY,status.state)
                    val index=items.indexOf(status)
                    val view=list.adapter.getView(index,null,list) as android.widget.TextView
                    assertEquals(ctx.getString(R.string.search_embedded_page_partial_retry),view.text.toString())
                    assertFalse(items.any{it===SearchRow.EmbeddedPageEnd})
                }
                SystemClock.sleep(300);assertEquals(listOf(1,2,2,3),pages.toList())
                click{it is SearchRow.EmbeddedMore&&it.retry}
                awaitRows(2,end=true)
                inst.runOnMainSync{
                    val urls=(0 until list.adapter.count).mapNotNull{(list.adapter.getItem(it) as? SearchRow.EmbeddedResult)?.hit?.url}
                    assertEquals(listOf(hit.url,next.url),urls)
                    assertTrue((0 until list.adapter.count).any{list.adapter.getItem(it) is SearchRow.Web})
                    assertTrue((0 until list.adapter.count).any{
                        (list.adapter.getItem(it) as? SearchRow.EmbeddedFilters)?.options?.category==com.dpsmpx.dplauncher.core.EmbeddedCategory.NEWS
                    })
                }
                var applied=0
                lateinit var dialog:android.app.AlertDialog
                fun openFilters(){
                    inst.runOnMainSync{
                        dialog=home.showEmbeddedFilters(onChanged={applied++;home.refreshSearchResults()},
                            onSetup={error("Unexpected server setup")})
                    }
                    inst.waitForIdleSync()
                }
                fun pressFilterButton(which:Int){
                    inst.runOnMainSync{assertTrue(dialog.getButton(which).performClick())}
                    inst.waitForIdleSync()
                }
                openFilters()
                pressFilterButton(android.app.AlertDialog.BUTTON_NEUTRAL)
                assertEquals("NEWS",prefs.getString("embeddedWebCategory",null))
                pressFilterButton(android.app.AlertDialog.BUTTON_NEGATIVE)
                assertEquals(0,applied)
                assertEquals("MONTH",prefs.getString("embeddedWebPeriod",null))
                inst.runOnMainSync{
                    assertTrue((0 until list.adapter.count).any{list.adapter.getItem(it) is SearchRow.EmbeddedResult})
                }
                openFilters()
                pressFilterButton(android.app.AlertDialog.BUTTON_NEUTRAL)
                pressFilterButton(android.app.AlertDialog.BUTTON_POSITIVE)
                assertEquals(1,applied)
                assertEquals("GENERAL",prefs.getString("embeddedWebCategory",null))
                assertEquals("ANY",prefs.getString("embeddedWebPeriod",null))
                assertEquals("MODERATE",prefs.getString("embeddedWebSafeSearch",null))
                inst.runOnMainSync{
                    assertFalse((0 until list.adapter.count).any{
                        list.adapter.getItem(it) is SearchRow.EmbeddedResult||list.adapter.getItem(it) is SearchRow.EmbeddedMore
                    })
                    assertTrue((0 until list.adapter.count).any{list.adapter.getItem(it)===SearchRow.EmbeddedAction})
                }
                openFilters()
                pressFilterButton(android.app.AlertDialog.BUTTON_POSITIVE)
                assertEquals(1,applied)
                inst.runOnMainSync{
                    val settings=EmbeddedSearchSettings(home,prefs)
                    fun assertBrowserOnly(){
                        home.refreshSearchResults()
                        val items=(0 until list.adapter.count).map{list.adapter.getItem(it)}
                        assertTrue(items.any{it is SearchRow.Web})
                        assertFalse(items.any{it===SearchRow.EmbeddedSetup||it===SearchRow.EmbeddedAction||it is SearchRow.EmbeddedFilters})
                    }
                    settings.setVisibleInSearch(false)
                    assertBrowserOnly()
                    settings.setVisibleInSearch(true)
                    home.refreshSearchResults()
                    assertTrue((0 until list.adapter.count).any{list.adapter.getItem(it)===SearchRow.EmbeddedAction})
                    check(prefs.edit().remove("embeddedWebEndpoint").remove("embeddedWebVisible").commit())
                    assertBrowserOnly()
                    settings.setVisibleInSearch(true)
                    home.refreshSearchResults()
                    assertTrue((0 until list.adapter.count).any{list.adapter.getItem(it)===SearchRow.EmbeddedSetup})
                    assertTrue((0 until list.adapter.count).any{list.adapter.getItem(it) is SearchRow.Web})
                    assertFalse((0 until list.adapter.count).any{list.adapter.getItem(it)===SearchRow.EmbeddedAction})
                    field.setText("new query")
                    home.embeddedWebClientForTest=null
                }
                assertEquals(listOf(1,2,2,3,3),pages.toList())
            }
        }finally{
            check(prefs.edit().apply{
                if(oldMode==null)remove("mode")else putString("mode",oldMode)
                if(oldEndpoint==null)remove("embeddedWebEndpoint")else putString("embeddedWebEndpoint",oldEndpoint)
                if(oldVisibility==null)remove("embeddedWebVisible")else putBoolean("embeddedWebVisible",oldVisibility)
                if(oldCategory==null)remove("embeddedWebCategory")else putString("embeddedWebCategory",oldCategory)
                if(oldPeriod==null)remove("embeddedWebPeriod")else putString("embeddedWebPeriod",oldPeriod)
                if(oldSafe==null)remove("embeddedWebSafeSearch")else putString("embeddedWebSafeSearch",oldSafe)
            }.commit())
        }
    }
    @Test fun searchFromEmptyCell(){exercise(false)}
    @Test fun settingsCategoriesFromRightSwipe(){exercise(true)}
    internal fun exercise(settingsSwipe:Boolean,afterSearch:((HomeActivity)->Unit)?=null){
        val inst=InstrumentationRegistry.getInstrumentation()
        val ctx=inst.targetContext
        val activity=inst.startActivitySync(Intent(ctx,HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try{
            var point:Pair<Float,Float>?=null
            val deadline=SystemClock.uptimeMillis()+15000L
            while(point==null&&SystemClock.uptimeMillis()<deadline){
                inst.waitForIdleSync()
                inst.runOnMainSync{
                    val g=find(activity.window.decorView,GridView::class.java)
                    if(g!=null)for(i in 0 until g.childCount){
                        val child=g.getChildAt(i)
                        if(i>=g.numColumns*2&&child.contentDescription==ctx.getString(R.string.empty_cell)&&child.isShown&&child.height>0){
                            val cell=visibleCell(activity.window.decorView,g,i) ?: continue
                            // Need room for a downward or rightward swipe, not a system edge.
                            val distance=64*ctx.resources.displayMetrics.density
                            if(cell.y+distance<activity.window.decorView.height&&cell.x+distance<activity.window.decorView.width){
                                point=cell.x to cell.y;break
                            }
                        }
                    }
                }
                if(point==null)SystemClock.sleep(100)
            }
            val (x,y)=requireNotNull(point){"No empty cell on fresh emulator"}
            val distance=64*ctx.resources.displayMetrics.density
            val down=SystemClock.uptimeMillis()
            fun event(action:Int,dy:Float){
                val e=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,x+if(settingsSwipe)dy else 0f,y+if(settingsSwipe)0f else dy,0)
                e.source=android.view.InputDevice.SOURCE_TOUCHSCREEN
                dispatch(activity as HomeActivity,e)
            }
            event(MotionEvent.ACTION_DOWN,0f)
            for(i in 1..5){SystemClock.sleep(25);event(MotionEvent.ACTION_MOVE,distance*i/5)}
            event(MotionEvent.ACTION_UP,distance)
            inst.waitForIdleSync()
            inst.runOnMainSync{
                if(settingsSwipe){
                    val category=findText(activity.window.decorView,ctx.getString(R.string.settings_workspace))
                    assertNotNull("Rightward swipe opens settings categories",category)
                    recordMaterialExample(requireNotNull(activity.findViewById<View>(android.R.id.content)),"settings")
                    category!!.performClick()
                    assertNotNull("Workspace page",findText(activity.window.decorView,ctx.getString(R.string.accessible_preset)))
                    val back=findText(activity.window.decorView,ctx.getString(R.string.settings_back))
                    assertNotNull(back);back!!.performClick()
                    assertNotNull(findText(activity.window.decorView,ctx.getString(R.string.settings_workspace)))
                }else assertNotNull("Downward swipe must open search",find(activity.window.decorView,EditText::class.java))
            }
            // Optional follow-up drives the actual opened settings/search page.
            afterSearch?.invoke(activity as HomeActivity)
        }finally{inst.runOnMainSync{activity.finish()};inst.waitForIdleSync()}
    }
    /** Exercises real mode picker, query filtering, and the IME Go path.
     * Synthetic folder is confined to the disposable emulator and removed in finally.
     */
    @Test fun commandSearchSwitchesModeRecreatesAndEnterOpensFirstShortcut(){
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("dpDisposable")=="true")
        assertTrue("Fixture must never change physical-device workspace",
            Build.HARDWARE in listOf("ranchu","goldfish")||Build.FINGERPRINT.startsWith("generic"))
        val inst=InstrumentationRegistry.getInstrumentation()
        val ctx=inst.targetContext
        val automation=inst.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
        val prefs=ctx.getSharedPreferences("contact_search",android.content.Context.MODE_PRIVATE)
        val oldMode=prefs.getString("mode",null)
        val ui=ctx.getSharedPreferences("ui",android.content.Context.MODE_PRIVATE)
        val oldHistory=ui.getString("history",null)
        val store=WorkspaceStore(ctx)
        val original=store.load()
        val fixture=store.decodeWorkspace(store.encodeWorkspace(original))
        val name="DpSearchShortcut"+java.util.UUID.randomUUID().toString().take(8)
        val url="https://search-fixture.example.test/"+name
        val id=com.dpsmpx.dplauncher.core.WebLink.id(url)
        val hidden=SearchHidden(ctx)
        val hiddenKey=SearchHidden.app(id)
        assertTrue(fixture.createFolder(Workspace.newFolderId(),name,Workspace.ROOT))
        assertTrue(fixture.createWeb(name,url))
        fun await(label:String,condition:()->Boolean){
            val deadline=SystemClock.uptimeMillis()+10000
            do{
                var met=false
                inst.runOnMainSync{met=condition()}
                if(met)return
                SystemClock.sleep(80)
            }while(SystemClock.uptimeMillis()<deadline)
            fail(label)
        }
        val oldFlags=automation.serviceInfo.flags
        fun chooseShortcutMode(activity:HomeActivity){
            val deadline=SystemClock.uptimeMillis()+15000
            var recovered=false
            var opened=false
            do{
                if(opened&&QaWindows.clickText(automation,ctx.packageName,"shortcuts/"))return
                if(!recovered&&QaWindows.closeStockLauncherAnr(automation)){
                    recovered=true
                    opened=false
                }
                // Synthetic Activity dispatch can run before the actual window
                // regains focus (e.g. after the previous test or a system dialog).
                // Wait until the mode button is visible and ready to open its dialog.
                if(!opened){
                    inst.runOnMainSync{
                        val prefix=activity.findViewById<Button>(R.id.search_mode)
                        if(activity.hasWindowFocus()&&prefix!=null&&prefix.isAttachedToWindow&&
                            prefix.isShown&&prefix.isLaidOut&&!prefix.isLayoutRequested){
                            opened=prefix.performClick()
                        }
                    }
                }
                SystemClock.sleep(100)
            }while(SystemClock.uptimeMillis()<deadline)
            val root=automation.rootInActiveWindow
            try{fail("Could not select shortcuts/ from the mode picker; active package="+root?.packageName)}
            finally{root?.recycle()}
        }
        try{
            automation.serviceInfo=automation.serviceInfo.apply{flags=flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS}
            store.save(fixture)
            prefs.edit().putString("mode","FOLDERS").commit()
            exercise(false){activity->
                inst.runOnMainSync{
                    val prefix=activity.findViewById<Button>(R.id.search_mode)
                    val field=activity.findViewById<EditText>(R.id.search_query)
                    assertEquals("full/",prefix.text.toString())
                    assertEquals("FULL",prefs.getString("mode",null))
                    field.setText("apps/"+name)
                    assertEquals("apps/",prefix.text.toString())
                    assertEquals(name,field.text.toString())
                    assertEquals("Apps mode excludes folders and shortcuts",0,activity.findViewById<ListView>(R.id.search_results).adapter.count)
                }
                chooseShortcutMode(activity)
                await("Shortcut mode must preserve query and exclude same-named folder"){
                    activity.findViewById<Button>(R.id.search_mode)?.text.toString()=="shortcuts/"&&
                        activity.findViewById<EditText>(R.id.search_query)?.text.toString()==name&&
                        activity.findViewById<ListView>(R.id.search_results)?.adapter?.count==1
                }
                // Exercise the real long-press menu and the search-only filter.
                inst.runOnMainSync{
                    val list=activity.findViewById<ListView>(R.id.search_results)
                    assertTrue(list.onItemLongClickListener.onItemLongClick(list,list.getChildAt(0),0,list.adapter.getItemId(0)))
                }
                val hideText=activity.getString(R.string.search_hide_result)
                val hideDeadline=SystemClock.uptimeMillis()+15000
                var hiddenClicked=false
                do{
                    hiddenClicked=QaWindows.clickText(automation,ctx.packageName,hideText)
                    if(!hiddenClicked)SystemClock.sleep(80)
                }while(!hiddenClicked&&SystemClock.uptimeMillis()<hideDeadline)
                assertTrue("Hide must be reachable from long-press menu",hiddenClicked)
                await("Hidden shortcut must disappear immediately"){
                    activity.findViewById<ListView>(R.id.search_results)?.adapter?.count==0&&hiddenKey in hidden.entries()
                }
                inst.runOnMainSync{
                    val undo=findText(activity.window.decorView,ctx.getString(R.string.search_undo_hide))
                    assertNotNull("Undo control must be visible",undo)
                    assertTrue(requireNotNull(undo).performClick())
                }
                await("Restoring search visibility restores result"){
                    activity.findViewById<ListView>(R.id.search_results)?.adapter?.count==1
                }
                inst.runOnMainSync{
                    val field=activity.findViewById<EditText>(R.id.search_query)
                    val prefix=activity.findViewById<Button>(R.id.search_mode)
                    val results=activity.findViewById<ListView>(R.id.search_results)
                    field.setText("apps/"+name)
                    assertEquals("apps/",prefix.text.toString())
                    assertEquals(name,field.text.toString())
                    assertEquals(0,results.adapter.count)
                    field.setText("SHORTCUTS/  "+name)
                    assertEquals("shortcuts/",prefix.text.toString())
                    assertEquals(name,field.text.toString())
                    assertEquals(1,results.adapter.count)
                    assertEquals("SHORTCUTS",prefs.getString("mode",null))
                    val clear=(field.parent as android.widget.LinearLayout).getChildAt(1)
                    assertTrue(clear.performClick());assertEquals("",field.text.toString())
                    assertFalse(clear.isEnabled);field.setText(name)
                    assertTrue(clear.isEnabled);assertEquals(1,results.adapter.count)
                }
                var recreated:HomeActivity?=null
                try{
                    inst.runOnMainSync{
                        val field=activity.findViewById<EditText>(R.id.search_query)
                        assertEquals(ctx.getString(R.string.search_hint_shortcuts),field.hint.toString())
                        assertEquals("SHORTCUTS",prefs.getString("mode",null))
                        field.requestFocus()
                        field.setSelection(2,6)
                        activity.recreate()
                    }
                    await("A distinct resumed HOME Activity must restore search"){
                        recreated=ActivityLifecycleMonitorRegistry.getInstance()
                            .getActivitiesInStage(Stage.RESUMED)
                            .filterIsInstance<HomeActivity>().firstOrNull{it!==activity}
                        val restored=recreated
                        restored!=null&&restored.findViewById<EditText>(R.id.search_query)!=null&&
                            restored.findViewById<ListView>(R.id.search_results)?.adapter?.count==1
                    }
                    val restored=requireNotNull(recreated)
                    inst.runOnMainSync{
                        val field=restored.findViewById<EditText>(R.id.search_query)
                        assertEquals(name,field.text.toString())
                        assertEquals("shortcuts/",restored.findViewById<Button>(R.id.search_mode).text.toString())
                        assertEquals(ctx.getString(R.string.search_hint_shortcuts),field.hint.toString())
                        assertEquals(2,field.selectionStart)
                        assertEquals(6,field.selectionEnd)
                        assertTrue("Restored input receives focus",field.hasFocus())
                    }
                    // Capture the real launch intent and block external browsing on the emulator.
                    val filter=android.content.IntentFilter(Intent.ACTION_VIEW).apply{
                        addCategory(Intent.CATEGORY_BROWSABLE)
                        addDataScheme("https")
                        addDataAuthority("search-fixture.example.test",null)
                    }
                    val monitor=inst.addMonitor(filter,null,true)
                    try{
                        inst.runOnMainSync{restored.findViewById<EditText>(R.id.search_query).onEditorAction(EditorInfo.IME_ACTION_GO)}
                        await("IME Go after recreation must dispatch the first shortcut"){monitor.hits==1}
                    }finally{inst.removeMonitor(monitor)}
                }finally{
                    inst.runOnMainSync{recreated?.finish()}
                    inst.waitForIdleSync()
                }
            }
            exercise(false){activity->
                inst.runOnMainSync{
                    assertEquals("shortcuts/",activity.findViewById<Button>(R.id.search_mode).text.toString())
                }
            }
        }finally{
            automation.serviceInfo=automation.serviceInfo.apply{flags=oldFlags}
            hidden.restore(hiddenKey)
            store.save(original)
            if(oldMode==null)prefs.edit().remove("mode").commit() else prefs.edit().putString("mode",oldMode).commit()
            if(oldHistory==null)ui.edit().remove("history").commit() else ui.edit().putString("history",oldHistory).commit()
        }
    }
    /** Large synthetic shortcut catalog inside a folder, not 2000 installed APKs. Diagnostic timings
     * are main-thread preparation times, not display presentation or device SLA.
     */
    @Test fun largeShortcutSearchAndFolderGridRemainVirtualized(){
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("dpDisposable")=="true")
        assertTrue(Build.HARDWARE in listOf("ranchu","goldfish")||Build.FINGERPRINT.startsWith("generic"))
        val inst=InstrumentationRegistry.getInstrumentation()
        val ctx=inst.targetContext
        val prefs=ctx.getSharedPreferences("contact_search",android.content.Context.MODE_PRIVATE)
        val ui=ctx.getSharedPreferences("ui",android.content.Context.MODE_PRIVATE)
        val oldMode=prefs.getString("mode",null)
        val oldHistory=ui.getString("history",null)
        val store=WorkspaceStore(ctx)
        val original=store.load()
        val fixture=store.decodeWorkspace(store.encodeWorkspace(original))
        val parent=Workspace.newFolderId()
        val token=java.util.UUID.randomUUID().toString().take(8)
        val parentName="DpBulkContainer"+token
        val prefix="DpBulkItem"+token
        fun name(i:Int)=prefix+i.toString().padStart(4,'0')
        assertTrue(fixture.createFolder(parent,parentName,Workspace.ROOT))
        val children=(0 until 2000).map{i->
            val url="https://scale.example.test/"+token+"/"+i
            com.dpsmpx.dplauncher.core.Entry(com.dpsmpx.dplauncher.core.WebLink.id(url),com.dpsmpx.dplauncher.core.Kind.WEB,name(i),parent,i,i,payload=url)
        }
        assertTrue(fixture.restore(fixture.snapshot().map{if(it.id==parent)it.copy(folderModes=0)else it}+children,true))
        fun await(label:String,condition:()->Boolean){
            val deadline=SystemClock.uptimeMillis()+15000L
            do{
                inst.waitForIdleSync()
                var met=false
                inst.runOnMainSync{met=condition()}
                if(met)return
                SystemClock.sleep(50)
            }while(SystemClock.uptimeMillis()<deadline)
            fail(label)
        }
        try{
            store.save(fixture)
            assertTrue(prefs.edit().putString("mode","SHORTCUTS").commit())
            exercise(false){activity->
                val samples=mutableListOf<Long>()
                var broadQueryUs=0L
                var warmBroadQueryUs=0L
                var openFolderUs=0L
                var listChildren=0
                var gridChildren=0
                // Allow scheduled traversal/render work between user-like actions.
                // This pause is outside the synchronous action timing.
                fun settle(){inst.waitForIdleSync();SystemClock.sleep(120);inst.waitForIdleSync()}
                fun phase(name:String,block:()->Unit){
                    settle()
                    WindowFrameProbe(activity.window,name).use{block();settle()}
                }
                fun broadReady(){
                    await("Initial large result list is laid out"){
                        val list=activity.findViewById<ListView>(R.id.search_results)
                        list.isLaidOut&&!list.isLayoutRequested&&list.childCount in 1 until 2000&&list.adapter.count==2000
                    }
                }
                phase("catalog_broad_cold"){
                inst.runOnMainSync{
                    val field=activity.findViewById<EditText>(R.id.search_query)
                    val list=activity.findViewById<ListView>(R.id.search_results)
                    val start=SystemClock.elapsedRealtimeNanos()
                    field.setText(prefix)
                    broadQueryUs=(SystemClock.elapsedRealtimeNanos()-start)/1000
                    assertEquals(2000,list.adapter.count)
                }
                broadReady()
                }
                inst.runOnMainSync{activity.findViewById<EditText>(R.id.search_query).setText("")}
                phase("catalog_broad_warm"){
                    inst.runOnMainSync{
                        val field=activity.findViewById<EditText>(R.id.search_query)
                        val list=activity.findViewById<ListView>(R.id.search_results)
                        val warmStart=SystemClock.elapsedRealtimeNanos()
                        field.setText(prefix)
                        warmBroadQueryUs=(SystemClock.elapsedRealtimeNanos()-warmStart)/1000
                        assertEquals(2000,list.adapter.count)
                    }
                    broadReady()
                }
                android.util.Log.i("DPLauncherScale","broad_cold_us=$broadQueryUs broad_warm_us=$warmBroadQueryUs")
                var lastPositionRequest=0L
                var listState=""
                phase("catalog_list_scroll"){
                try{
                    await("Large result list scrolls without materializing all rows"){
                        val list=activity.findViewById<ListView>(R.id.search_results)
                        listChildren=list.childCount
                        val lastIndex=1999-list.firstVisiblePosition
                        val last=if(lastIndex in 0 until list.childCount)list.getChildAt(lastIndex)else null
                        val reached=list.lastVisiblePosition==1999&&listChildren in 1 until 2000&&
                            last!=null&&findText(last,name(1999))!=null
                        listState="first=${list.firstVisiblePosition} last=${list.lastVisiblePosition} children=$listChildren count=${list.adapter.count} height=${list.height} layoutRequested=${list.isLayoutRequested} touchMode=${list.isInTouchMode} bound=${last!=null&&findText(last,name(1999))!=null}"
                        // IME/insets and the async catalog refresh may replace a pending layout.
                        // Reissue only on a settled list, with time for the requested layout to run.
                        val now=SystemClock.uptimeMillis()
                        if(!reached&&list.adapter.count==2000&&list.height>0&&!list.isLayoutRequested&&now-lastPositionRequest>=500L){
                            lastPositionRequest=now
                            list.setSelectionFromTop(1999,0)
                        }
                        reached
                    }
                }finally{
                    android.util.Log.i("DPLauncherScale","list_state $listState")
                }
                }
                // Dropping caches under real memory-pressure callbacks must not
                // lose results, the visible anchor or the prepared query semantics.
                phase("catalog_cache_refresh"){
                var refreshUs=0L
                inst.runOnMainSync{
                    val list=activity.findViewById<SearchResultList>(R.id.search_results)
                    val index=1999-list.firstVisiblePosition
                    val last=if(index in 0 until list.childCount)list.getChildAt(index)else null
                    android.util.Log.i("DPLauncherScale","before_refresh first=${list.firstVisiblePosition} last=${list.lastVisiblePosition} count=${list.count} height=${list.height} ${list.anchorState()}")
                    assertTrue("The settled pre-refresh list still owns its final visible row",
                        list.reachedEnd()&&last!=null&&findText(last,name(1999))!=null&&list.hasEndAnchor())
                    val start=SystemClock.elapsedRealtimeNanos()
                    @Suppress("DEPRECATION")
                    activity.onTrimMemory(android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW)
                    activity.refreshSearchResults()
                    refreshUs=(SystemClock.elapsedRealtimeNanos()-start)/1000
                    android.util.Log.i("DPLauncherScale","immediate_refresh first=${list.firstVisiblePosition} last=${list.lastVisiblePosition} count=${list.count} height=${list.height} ${list.anchorState()}")
                }
                android.util.Log.i("DPLauncherScale","cache_refresh_us=$refreshUs")
                try{
                    await("Background refresh preserves the final visible search row"){
                        val list=activity.findViewById<ListView>(R.id.search_results)
                        val index=1999-list.firstVisiblePosition
                        val last=if(index in 0 until list.childCount)list.getChildAt(index)else null
                        listState="first=${list.firstVisiblePosition} last=${list.lastVisiblePosition} count=${list.count} height=${list.height} requested=${list.isLayoutRequested} bound=${last!=null&&findText(last,name(1999))!=null} ${(list as SearchResultList).anchorState()}"
                        list.lastVisiblePosition==1999&&list.childCount in 1 until 2000&&
                            last!=null&&findText(last,name(1999))!=null
                    }
                }finally{android.util.Log.i("DPLauncherScale","after_refresh $listState")}
                }
                // A new broad query must cancel an old end anchor, even after
                // a deferred repair. No programmatic scroll in this assertion.
                inst.runOnMainSync{
                    val field=activity.findViewById<EditText>(R.id.search_query)
                    field.setText(name(0))
                    field.setText(prefix)
                }
                await("Explicit new query starts at the top, not the previously pinned end"){
                    val list=activity.findViewById<SearchResultList>(R.id.search_results)
                    list.count==2000&&list.firstVisiblePosition==0&&!list.isLayoutRequested&&
                        list.childCount in 1 until 2000&&findText(list.getChildAt(0),name(0))!=null
                }
                settle()
                inst.runOnMainSync{
                    val list=activity.findViewById<SearchResultList>(R.id.search_results)
                    assertEquals("No delayed end recovery after query reset",0,list.firstVisiblePosition)
                }
                phase("catalog_query_paced"){
                    for(i in 0 until 40){
                        inst.runOnMainSync{
                            val field=activity.findViewById<EditText>(R.id.search_query)
                            val list=activity.findViewById<ListView>(R.id.search_results)
                            val start=SystemClock.elapsedRealtimeNanos()
                            field.setText(name(i*49))
                            samples.add((SystemClock.elapsedRealtimeNanos()-start)/1000)
                            assertTrue(list.adapter.count>=1)
                            val first=list.adapter.getView(0,null,list)
                            assertNotNull("Exact shortcut must rank first",findText(first,name(i*49)))
                        }
                        settle()
                    }
                }
                inst.runOnMainSync{
                    val field=activity.findViewById<EditText>(R.id.search_query)
                    val list=activity.findViewById<ListView>(R.id.search_results)
                    field.setText(parentName)
                    assertEquals("Folder is not a search result",0,list.adapter.count)
                    inst.callActivityOnNewIntent(activity,Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
                }
                phase("catalog_folder_open"){
                await("Parent folder is reachable on the actual desktop"){
                    val grid=find(activity.window.decorView,GridView::class.java) ?: return@await false
                    val item=(0 until grid.childCount).map{grid.getChildAt(it)}.firstOrNull{
                        it.contentDescription==ctx.getString(R.string.folder_accessibility,parentName)
                    } ?: return@await false
                    val slot=grid.getPositionForView(item)
                    if(slot<0)return@await false
                    val start=SystemClock.elapsedRealtimeNanos()
                    val opened=grid.performItemClick(item,slot,slot.toLong())
                    openFolderUs=(SystemClock.elapsedRealtimeNanos()-start)/1000
                    opened
                }
                await("Large folder grid is laid out"){
                    val grid=find(activity.window.decorView,GridView::class.java)
                    grid!=null&&grid.isLaidOut&&!grid.isLayoutRequested&&grid.count>=2000&&grid.childCount in 1 until 2000
                }
                }
                var gridRequest=0L
                var gridState=""
                phase("catalog_grid_scroll"){
                try{
                    await("Last folder cell is reachable"){
                        val grid=find(activity.window.decorView,GridView::class.java) ?: return@await false
                        gridChildren=grid.childCount
                        val index=1999-grid.firstVisiblePosition
                        val last=if(index in 0 until grid.childCount)grid.getChildAt(index)else null
                        gridState="first=${grid.firstVisiblePosition} last=${grid.lastVisiblePosition} children=$gridChildren count=${grid.count} layoutRequested=${grid.isLayoutRequested}"
                        val reached=grid.firstVisiblePosition<=1999&&grid.lastVisiblePosition>=1999&&gridChildren in 1 until 2000&&
                            last?.contentDescription==name(1999)
                        // A pending IME/catalog layout can invalidate a selection request.
                        // Retry only on a settled grid, and still require the actual bound cell.
                        val now=SystemClock.uptimeMillis()
                        if(!reached&&grid.count>=2000&&grid.height>0&&!grid.isLayoutRequested&&now-gridRequest>=500L){
                            gridRequest=now;grid.setSelection(1999)
                        }
                        reached
                    }
                }finally{
                    android.util.Log.i("DPLauncherScale","grid_state $gridState")
                }
                }
                val sorted=samples.sorted()
                android.util.Log.i("DPLauncherScale","entries=2000 query_samples=${sorted.size} query_p95_us=${sorted[37]} query_max_us=${sorted.last()} broad_query_us=$broadQueryUs open_folder_us=$openFolderUs list_attached=$listChildren grid_attached=$gridChildren process_pss_kib=${android.os.Debug.getPss()}")
                android.util.Log.i("DPLauncherScale","query_pacing=separate_ui_dispatches settle_ms=120 actions=${samples.size}")
            }
        }finally{
            store.save(original)
            if(oldMode==null)prefs.edit().remove("mode").commit() else prefs.edit().putString("mode",oldMode).commit()
            if(oldHistory==null)ui.edit().remove("history").commit() else ui.edit().putString("history",oldHistory).commit()
        }
    }
    /** Disposable synthetic folder grid matrix; not a substitute for installed APK catalogs. */
    @Test fun syntheticFolderGridScaleMatrixRemainsVirtualized(){
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("dpDisposable")=="true")
        assertTrue(Build.HARDWARE in listOf("ranchu","goldfish")||Build.FINGERPRINT.startsWith("generic"))
        val inst=InstrumentationRegistry.getInstrumentation()
        val ctx=inst.targetContext
        val store=WorkspaceStore(ctx)
        val original=store.load()
        val fixture=store.decodeWorkspace(store.encodeWorkspace(original))
        val sizes=listOf(50,200,500,2000)
        val token=java.util.UUID.randomUUID().toString().take(8)
        val folderIds=sizes.associateWith{Workspace.newFolderId()}
        val folderNames=sizes.associateWith{"DpScaleFolder"+it+"_"+token}
        for(size in sizes)assertTrue(fixture.createFolder(folderIds.getValue(size),folderNames.getValue(size),Workspace.ROOT))
        val children=sizes.flatMap{size->
            (0 until size).map{i->
                val label="DpScaleItem"+size+"_"+token+i.toString().padStart(4,'0')
                val url="https://scale.example.test/$token/$size/$i"
                com.dpsmpx.dplauncher.core.Entry(
                    com.dpsmpx.dplauncher.core.WebLink.id(url),
                    com.dpsmpx.dplauncher.core.Kind.WEB,label,folderIds.getValue(size),i,i,payload=url
                )
            }
        }
        val prepared=fixture.snapshot().map{if(it.id in folderIds.values)it.copy(folderModes=0)else it}+children
        assertTrue(fixture.restore(prepared,true))
        fun await(label:String,condition:()->Boolean){
            val deadline=SystemClock.uptimeMillis()+15000L
            do{
                inst.waitForIdleSync()
                var met=false
                inst.runOnMainSync{met=condition()}
                if(met)return
                SystemClock.sleep(50)
            }while(SystemClock.uptimeMillis()<deadline)
            fail(label)
        }
        var home:HomeActivity?=null
        try{
            store.save(fixture)
            // Test the folder itself, without first opening search/IME and
            // racing an unrelated asynchronous inset/focus transition.
            val activity=inst.startActivitySync(Intent(ctx,HomeActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as HomeActivity
            home=activity
            for(size in sizes){
                    val folderLabel=ctx.getString(R.string.folder_accessibility,folderNames.getValue(size))
                    await("Root folder $size is visible"){
                        val grid=find(activity.window.decorView,GridView::class.java)?:return@await false
                        grid.isLaidOut&&!grid.isLayoutRequested&&
                            (0 until grid.childCount).any{grid.getChildAt(it).contentDescription==folderLabel}
                    }
                    var openFolderUs=0L
                    var scrollRequestUs=0L
                    var adapterCount=0
                    var attached=0
                    var pss=0L
                    var lastBound=false
                    var lastRequestAt=0L
                    var selectionRequests=0
                    var lastGrid:GridView?=null
                    var detail="not observed"
                    val expectedId=children.first{it.parent==folderIds.getValue(size)&&it.label=="DpScaleItem"+size+"_"+token+(size-1).toString().padStart(4,'0')}.id
                    val expectedLabel="DpScaleItem"+size+"_"+token+(size-1).toString().padStart(4,'0')
                    fun targetGrid(grid:GridView):Boolean{
                        if(!grid.isAttachedToWindow||!grid.isLaidOut||grid.isLayoutRequested||grid.height<=0||grid.count<size)return false
                        return (grid.adapter.getItem(size-1) as? com.dpsmpx.dplauncher.core.Entry)?.id==expectedId
                    }
                    WindowFrameProbe(activity.window,"catalog_scale_$size").use{
                        inst.runOnMainSync{
                            val root=find(activity.window.decorView,GridView::class.java)!!
                            val item=(0 until root.childCount).map{root.getChildAt(it)}
                                .firstOrNull{it.contentDescription==folderLabel}
                            assertNotNull("Folder $size is attached",item)
                            val slot=root.getPositionForView(item!!)
                            assertTrue("Folder $size has a valid root slot",slot>=0)
                            val start=SystemClock.elapsedRealtimeNanos()
                            assertTrue("Folder $size opens",root.performItemClick(item,slot,slot.toLong()))
                            openFolderUs=(SystemClock.elapsedRealtimeNanos()-start)/1000
                        }
                        await("Folder $size has a bounded grid"){
                            val grid=find(activity.window.decorView,GridView::class.java)?:return@await false
                            targetGrid(grid)&&grid.childCount in 1..minOf(grid.count,128)
                        }
                        inst.runOnMainSync{
                            val grid=find(activity.window.decorView,GridView::class.java)!!
                            adapterCount=grid.count
                            attached=grid.childCount
                            val start=SystemClock.elapsedRealtimeNanos()
                            assertTrue("Correct folder adapter before scrolling",targetGrid(grid))
                            grid.setSelection(size-1)
                            scrollRequestUs=(SystemClock.elapsedRealtimeNanos()-start)/1000
                            lastGrid=grid
                            lastRequestAt=SystemClock.uptimeMillis()
                            selectionRequests++
                        }
                        try{
                            await("Last real folder item $size is bound"){
                                val grid=find(activity.window.decorView,GridView::class.java)?:return@await false
                                val index=size-1-grid.firstVisiblePosition
                                val last=if(index in 0 until grid.childCount)grid.getChildAt(index)else null
                                val correct=targetGrid(grid)
                                val bound=correct&&grid.lastVisiblePosition>=size-1&&
                                    grid.childCount in 1..minOf(grid.count,128)&&
                                    last?.contentDescription==expectedLabel&&last.parent===grid&&
                                    visibleCell(activity.window.decorView,grid,index)?.slot==size-1
                                detail="count=${grid.count} first=${grid.firstVisiblePosition} last=${grid.lastVisiblePosition} "+
                                    "attached=${grid.childCount} layoutRequested=${grid.isLayoutRequested} "+
                                    "touchMode=${grid.isInTouchMode} correctAdapter=$correct replaced=${lastGrid!==grid} "+
                                    "targetLabel=${last?.contentDescription} requests=$selectionRequests"
                                val now=SystemClock.uptimeMillis()
                                // A catalog/inset render can replace the grid or displace
                                // a pending request. Reissue only for the exact target
                                // adapter on a settled layout, never on a different folder.
                                if(!bound&&correct&&now-lastRequestAt>=500L){
                                    grid.setSelection(size-1)
                                    lastGrid=grid
                                    lastRequestAt=now
                                    selectionRequests++
                                }
                                bound
                            }
                        }finally{
                            android.util.Log.i("DPLauncherScale","grid_state size=$size $detail")
                        }
                        lastBound=true
                        inst.runOnMainSync{pss=android.os.Debug.getPss()}
                    }
                    assertTrue("Adapter includes all real entries",adapterCount>=size)
                    assertTrue("Grid attaches a bounded number of views",attached in 1..minOf(adapterCount,128))
                    assertTrue("Last real item remains bound",lastBound)
                    android.util.Log.i("DPLauncherScale",
                        "catalog_scale=$size items=$size adapter_count=$adapterCount attached=$attached "+
                        "open_folder_us=$openFolderUs scroll_request_us=$scrollRequestUs "+
                        "process_pss_kib=$pss last_bound=$lastBound selection_requests=$selectionRequests")
                    if(size==2000){
                        var measured:GridView?=null
                        await("Settled 2000-item grid before paced scrolling"){
                            val grid=find(activity.window.decorView,GridView::class.java)?:return@await false
                            if(!targetGrid(grid)||!activity.catalogSettledForTest())return@await false
                            measured=grid
                            true
                        }
                        WorkspaceGridProbe(activity.window,requireNotNull(measured)).measure(folder=true)
                    }
                    inst.runOnMainSync{
                        inst.callActivityOnNewIntent(activity,Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
                    }
            }
        }finally{
            try{home?.let{activity->inst.runOnMainSync{activity.finish()};inst.waitForIdleSync()}}
            finally{store.save(original)}
        }
    }

    @Test fun cancelledLongPressDragKeepsLayout(){
        val inst=InstrumentationRegistry.getInstrumentation()
        val ctx=inst.targetContext
        val activity=inst.startActivitySync(Intent(ctx,HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try{
            val fixture=beginFolderHold(activity as HomeActivity,false)
            val (x,y)=fixture.source.let{it.x to it.y}
            val store=WorkspaceStore(ctx)
            val before=store.encodeWorkspace(store.load())
            fun event(action:Int,dx:Float,dy:Float){
                val e=MotionEvent.obtain(fixture.down,SystemClock.uptimeMillis(),action,x+dx,y+dy,0)
                e.source=android.view.InputDevice.SOURCE_TOUCHSCREEN
                dispatch(activity,e)
            }
            try{
                awaitDrag(activity)
                event(MotionEvent.ACTION_MOVE,64*ctx.resources.displayMetrics.density,48*ctx.resources.displayMetrics.density)
            }finally{event(MotionEvent.ACTION_CANCEL,0f,0f)}
            inst.waitForIdleSync()
            inst.runOnMainSync{assertNull("Cancel removes overlay",activity.findViewById<View>(R.id.gesture_overlay))}
            assertEquals("Cancelled drag must not persist layout changes",before,store.encodeWorkspace(store.load()))
        }finally{inst.runOnMainSync{activity.finish()}}
    }
    /** Mutating UI test runs only on an explicitly designated disposable emulator. */
    @Test fun committedDragMovesNewFolderToEmptyCell(){
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("dpDisposable")=="true")
        val inst=InstrumentationRegistry.getInstrumentation()
        val ctx=inst.targetContext
        val activity=inst.startActivitySync(Intent(ctx,HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        val store=WorkspaceStore(ctx)
        var original:com.dpsmpx.dplauncher.core.Workspace?=null
        try{
            val fixture=beginFolderHold(activity as HomeActivity,true)
            val (x,y)=fixture.source.let{it.x to it.y}
            val destination=requireNotNull(fixture.destination)
            val (tx,ty)=destination.let{it.x to it.y}
            val destinationSlot=destination.slot
            original=store.load()
            assertFalse(original.locked)
            fun event(action:Int,px:Float,py:Float){
                val e=MotionEvent.obtain(fixture.down,SystemClock.uptimeMillis(),action,px,py,0)
                e.source=android.view.InputDevice.SOURCE_TOUCHSCREEN
                dispatch(activity,e)
            }
            awaitDrag(activity)
            // Release in the same Activity-dispatched gesture, without a second touch.
            for(i in 1..5){event(MotionEvent.ACTION_MOVE,x+(tx-x)*i/5,y+(ty-y)*i/5);SystemClock.sleep(20)}
            event(MotionEvent.ACTION_UP,tx,ty);inst.waitForIdleSync()
            val orientation=if(ctx.resources.configuration.orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE)
                com.dpsmpx.dplauncher.core.Orientation.LANDSCAPE else com.dpsmpx.dplauncher.core.Orientation.PORTRAIT
            assertEquals("Drop must persist the actual destination slot",destinationSlot,store.load().get(com.dpsmpx.dplauncher.core.Workspace.NEW)?.slot(orientation))
        }finally{
            inst.runOnMainSync{activity.finish()};inst.waitForIdleSync()
            original?.let{store.save(it)}
        }
    }
}
