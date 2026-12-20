// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.UiAutomation
import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.view.MotionEvent
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.GridView
import android.widget.ImageView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DesktopBottomRowTest{
    @Test fun onlyLastDesktopRowGetsTheRemainderAcrossRebinds(){
        val inst=InstrumentationRegistry.getInstrumentation()
        inst.runOnMainSync{
            val parent=GridView(inst.targetContext)
            for(desktop in listOf(true,false)){
                val adapter=object:WorkspaceGridAdapter(emptyMap(),9,GridMetrics(3,2,47,5),desktop,"empty"){
                    override fun bindIcon(entry:Entry,recycled:View?):View=error("Unexpected icon")
                    override fun recordReuse(reused:Boolean){}
                }
                val cell=adapter.getView(0,null,parent)
                for(slot in listOf(1,3,5,6,4,0)){
                    assertSame(cell,adapter.getView(slot,cell,parent))
                    assertEquals(if(desktop&&slot in 3..5)52 else 47,cell.layoutParams.height)
                }
            }
        }
    }

    /** Exercise the live adapter with detached cells so we never mutate an
     * attached child behind GridView's recycler. Called on the UI thread. */
    private fun verifyRecycling(grid:GridView,emptySlot:Int,appSlot:Int){
        val adapter=requireNotNull(grid.adapter)
        assertEquals(0,adapter.getItemViewType(emptySlot))
        assertEquals(1,adapter.getItemViewType(appSlot))
        val empty=adapter.getView(emptySlot,null,grid)
        val params=empty.layoutParams
        assertTrue(params is AbsListView.LayoutParams)
        assertEquals(requireNotNull(grid.getChildAt(emptySlot-grid.firstVisiblePosition)).height,params.height)
        empty.setBackgroundColor(android.graphics.Color.RED)
        empty.alpha=.5f
        empty.contentDescription="stale"
        empty.isClickable=true
        empty.isLongClickable=true
        empty.isFocusable=true
        assertSame(empty,adapter.getView(emptySlot,empty,grid))
        assertSame(params,empty.layoutParams)
        assertFalse(empty.isClickable||empty.isLongClickable||empty.isFocusable)
        assertNull(empty.background)
        assertEquals(1f,empty.alpha,0f)
        assertEquals(grid.context.getString(R.string.empty_cell),empty.contentDescription)

        val icon=adapter.getView(appSlot,empty,grid)
        assertNotSame(empty,icon)
        assertTrue(icon is ImageView)
        val original=icon.contentDescription
        assertFalse(original.isNullOrEmpty())
        icon.contentDescription="stale"
        icon.layoutParams=AbsListView.LayoutParams(1,1)
        assertSame(icon,adapter.getView(appSlot,icon,grid))
        assertEquals(original,icon.contentDescription)
        assertEquals(-1,icon.layoutParams.width)
        assertEquals(requireNotNull(grid.getChildAt(appSlot-grid.firstVisiblePosition)).height,icon.layoutParams.height)
        val corrected=icon.layoutParams
        assertSame(icon,adapter.getView(appSlot,icon,grid))
        assertSame(corrected,icon.layoutParams)
        assertNotSame(icon,adapter.getView(emptySlot,icon,grid))
    }

    @Test fun realLastRowFitsWithAndWithoutDockAndOverflowRemainsAccessible(){
        assumeTrue(InstrumentationRegistry.getArguments().getString("dpDisposable")=="true")
        assertTrue(Build.HARDWARE in listOf("ranchu","goldfish")||Build.FINGERPRINT.startsWith("generic"))
        val inst=InstrumentationRegistry.getInstrumentation()
        val ctx=inst.targetContext
        val automation=inst.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
        val prefs=ctx.getSharedPreferences("ui",android.content.Context.MODE_PRIVATE)
        val keys=listOf("fixedDesktop","dockEnabled","independentLayout","cellDp","orientationMode","autoCategories")
        val old=prefs.all.filterKeys{it in keys}
        val store=WorkspaceStore(ctx)
        val original=store.load()
        var activity:HomeActivity?=null
        fun find(v:View):GridView?{
            if(v is GridView)return v
            if(v is ViewGroup)for(i in 0 until v.childCount)find(v.getChildAt(i))?.let{return it}
            return null
        }
        fun windowDiagnostic():String=runCatching{
            android.os.ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand("dumpsys window windows"))
                .bufferedReader().useLines{lines->lines.filter{
                    it.contains("mCurrentFocus=")||it.contains("mFocusedApp=")
                }.take(8).joinToString(" | ")}
        }.getOrElse{"window diagnostic unavailable: "+it.javaClass.simpleName}
        fun close(){
            val closing=activity ?: return
            inst.runOnMainSync{closing.finish()}
            // HOME is singleTask. waitForIdleSync alone does not guarantee
            // the asynchronous finish has reached onDestroy before relaunch.
            val deadline=SystemClock.uptimeMillis()+5000
            do{
                inst.waitForIdleSync()
                var destroyed=false
                inst.runOnMainSync{destroyed=closing.isDestroyed}
                if(destroyed){activity=null;return}
                SystemClock.sleep(50)
            }while(SystemClock.uptimeMillis()<deadline)
            error("Previous HOME instance not destroyed before relaunch: "+windowDiagnostic())
        }
        fun awaitGrid(home:HomeActivity,previous:GridView?=null):GridView{
            val deadline=SystemClock.uptimeMillis()+15000
            var recoveredExternalAnr=false
            var nextWindowCheck=SystemClock.uptimeMillis()+1000
            do{
                inst.waitForIdleSync()
                var result:GridView?=null
                var focused=false
                inst.runOnMainSync{
                    val grid=find(home.window.decorView)
                    focused=home.hasWindowFocus()
                    if(focused&&home.catalogSettledForTest()&&home.desktopViewportSettledForTest()&&
                        grid!=null&&grid!==previous&&grid.isLaidOut&&!grid.isLayoutRequested&&grid.childCount>0)
                        result=grid
                }
                result?.let{return it}
                // Reuse the same narrowly scoped recovery already used by
                // HomeGestureTest. Never dismiss DP Launcher ANRs or arbitrary
                // system dialogs; the real HOME focus assertion still applies.
                val now=SystemClock.uptimeMillis()
                if(!focused&&!recoveredExternalAnr&&now>=nextWindowCheck){
                    nextWindowCheck=now+500
                    recoveredExternalAnr=QaWindows.closeStockLauncherAnr(automation)
                }
                SystemClock.sleep(50)
            }while(SystemClock.uptimeMillis()<deadline)
            var diagnostic=""
            inst.runOnMainSync{
                val grid=find(home.window.decorView)
                diagnostic="focus=${home.hasWindowFocus()} catalog=${home.catalogSettledForTest()} "+
                    "viewport=${home.desktopViewportSettledForTest()} grid=${grid!=null} sameGrid=${grid===previous} "+
                    "laidOut=${grid?.isLaidOut} requested=${grid?.isLayoutRequested} children=${grid?.childCount} "+
                    home.desktopViewportDiagnosticForTest()
            }
            error("Desktop grid not ready with measured viewport: $diagnostic "+
                "externalAnrRecovered=$recoveredExternalAnr "+windowDiagnostic())
        }
        fun launch():GridView{
            val home=inst.startActivitySync(Intent(ctx,HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as HomeActivity
            activity=home
            return awaitGrid(home)
        }
        fun capacity(grid:GridView):Int{
            val cell=(48*grid.resources.displayMetrics.density+.5f).toInt()
            val metrics=WorkspaceGeometry.measure(grid.width-grid.paddingLeft-grid.paddingRight,
                grid.height-grid.paddingTop-grid.paddingBottom,cell)
            assertEquals("Columns follow actual viewport",metrics.columns,grid.numColumns)
            return metrics.capacity
        }
        fun dragToBottom(home:HomeActivity,grid:GridView,source:Int,destination:Int){
            var from=0f to 0f;var to=0f to 0f
            inst.runOnMainSync{
                fun center(slot:Int):Pair<Float,Float>{
                    val child=requireNotNull(grid.getChildAt(slot-grid.firstVisiblePosition))
                    val bounds=requireNotNull(WindowHitBounds.visible(home.window.decorView,child))
                    return bounds.centerX() to bounds.centerY()
                }
                from=center(source);to=center(destination)
            }
            val down=SystemClock.uptimeMillis()
            fun dispatch(action:Int,point:Pair<Float,Float>){
                inst.runOnMainSync{
                    val event=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,point.first,point.second,0)
                    event.source=android.view.InputDevice.SOURCE_TOUCHSCREEN
                    try{home.dispatchTouchEvent(event)}finally{event.recycle()}
                }
            }
            dispatch(MotionEvent.ACTION_DOWN,from)
            val deadline=SystemClock.uptimeMillis()+3000
            var held=false
            do{
                inst.runOnMainSync{held=home.findViewById<View>(R.id.gesture_overlay)!=null}
                if(held)break
                SystemClock.sleep(25)
            }while(SystemClock.uptimeMillis()<deadline)
            assertTrue("Real shortcut drag must start",held)
            dispatch(MotionEvent.ACTION_MOVE,to)
            dispatch(MotionEvent.ACTION_UP,to)
        }
        try{
            val scan=ProfileCatalog(ctx,ctx.getSystemService(LauncherApps::class.java)).scan(false)
            val catalog=scan.apps.map{(id,items)->CatalogItem(id,items.first().label.toString(),null)}
            assertTrue(catalog.isNotEmpty())
            val app=catalog.first().id
            for(dock in listOf(false,true)){
                val fixture=Workspace()
                assertTrue(fixture.reconcile(catalog,autoCategories=false))
                val source=fixture.freeSlot(Workspace.ROOT,Orientation.PORTRAIT)
                assertTrue(fixture.place(app,Workspace.ROOT,source,Orientation.PORTRAIT))
                store.save(fixture)
                check(prefs.edit().putBoolean("fixedDesktop",false).putBoolean("dockEnabled",dock)
                    .putBoolean("independentLayout",true).putBoolean("autoCategories",false)
                    .putInt("cellDp",48).putString("orientationMode","PORTRAIT").commit())
                val empty=launch()
                var slots=0
                var columns=0
                inst.runOnMainSync{
                    slots=capacity(empty);columns=empty.numColumns
                    assertEquals("Initial desktop matches actual viewport, dock=$dock",slots,empty.count)
                    assertTrue(slots>columns&&source<slots-columns)
                    assertFalse("Initial desktop scrolls, dock=$dock",empty.canScrollVertically(1))
                }
                // Place the shortcut through the real HOME gesture, in the same
                // measured window. Comparing estimated capacities across Activity
                // launches can confuse a system resize with an extra blank row.
                val home=requireNotNull(activity)
                dragToBottom(home,empty,source,slots-1)
                val full=awaitGrid(home,empty)
                inst.runOnMainSync{
                    assertEquals(slots,capacity(full))
                    assertEquals("No extra row, dock=$dock",slots,full.count)
                    assertFalse("Bottom shortcut must not create scroll, dock=$dock",full.canScrollVertically(1))
                    assertFalse(full.canScrollVertically(-1))
                    val child=requireNotNull(full.getChildAt(slots-1-full.firstVisiblePosition))
                    assertEquals(slots-1,full.getPositionForView(child))
                    assertTrue("Bottom shortcut must fit",child.bottom<=full.height-full.paddingBottom)
                    assertTrue(child.height>0)
                    verifyRecycling(full,source,slots-1)
                }
                close()
                val saved=store.load()
                assertEquals(slots-1,saved.get(app)?.portrait)
                // Independently validate a reopened window against its actual
                // capacity, including a real size change if the OS resized it.
                val reopened=launch()
                inst.runOnMainSync{
                    val measured=capacity(reopened)
                    if(slots<=measured){
                        assertEquals(measured,reopened.count)
                        assertFalse(reopened.canScrollVertically(1))
                    }else{
                        assertTrue(reopened.count>=slots)
                        assertTrue(reopened.canScrollVertically(1))
                    }
                }
                close()
                val overflowSlot=slots+2*columns
                assertTrue(saved.place(app,Workspace.ROOT,overflowSlot,Orientation.PORTRAIT))
                store.save(saved)
                val overflow=launch()
                inst.runOnMainSync{
                    assertTrue(overflowSlot>=capacity(overflow))
                    assertTrue("Actual overflow must remain scrollable",overflow.canScrollVertically(1))
                    assertTrue(overflow.count>overflowSlot)
                }
                if(!dock)WorkspaceGridProbe(requireNotNull(activity).window,overflow).measure(folder=false)
                close()
                assertEquals(overflowSlot,store.load().get(app)?.portrait)
                android.util.Log.i("DPDesktopQA","DP_DESKTOP_BOTTOM_ROW_PASS dock=$dock slots=$slots overflow_slot=$overflowSlot")
            }
        }finally{
            try{close()}finally{
            store.save(original)
            check(prefs.edit().apply{
                for(key in keys){
                    remove(key)
                    when(val value=old[key]){
                        is Boolean->putBoolean(key,value)
                        is Int->putInt(key,value)
                        is String->putString(key,value)
                    }
                }
            }.commit())
            }
        }
    }
}
