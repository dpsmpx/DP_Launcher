// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.GridLayout
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WidgetGridHostTest{
    @Test fun boundWidgetMovesBetweenShelfAndFixedGridWithoutMovingApps(){
        val inst=InstrumentationRegistry.getInstrumentation()
        assumeTrue(InstrumentationRegistry.getArguments().getString("dpDisposable")=="true")
        assertTrue(Build.HARDWARE in listOf("ranchu","goldfish")||Build.FINGERPRINT.startsWith("generic"))
        val ctx=inst.targetContext
        val ui=ctx.getSharedPreferences("ui",Context.MODE_PRIVATE)
        val statePrefs=ctx.getSharedPreferences("widget_host",Context.MODE_PRIVATE)
        val state=WidgetBindingState(statePrefs)
        assertTrue("Fresh emulator must not have user widget bindings",state.records().isEmpty()&&state.pending()<=0)
        val oldState=statePrefs.all
        val oldUi=ui.all
        val store=WorkspaceStore(ctx)
        val original=store.load()
        val manager=AppWidgetManager.getInstance(ctx)
        val component=ComponentName(ctx.packageName,ctx.packageName+".QaWidgetProvider")
        val host=AppWidgetHost(ctx,0x445057)
        val baselineIds=host.appWidgetIds.toSet()
        var id=-1
        var activity:HomeActivity?=null
        fun shell(command:String)=inst.uiAutomation.executeShellCommand(command).use{fd->
            android.os.ParcelFileDescriptor.AutoCloseInputStream(fd).bufferedReader().use{it.readText()}
        }
        fun find(v:View):AppWidgetHostView?{
            if(v is AppWidgetHostView&&v.appWidgetId==id)return v
            if(v is ViewGroup)for(i in 0 until v.childCount)find(v.getChildAt(i))?.let{return it}
            return null
        }
        fun findScroll(v:View):WidgetScrollGrid?{
            if(v is WidgetScrollGrid)return v
            if(v is ViewGroup)for(i in 0 until v.childCount)findScroll(v.getChildAt(i))?.let{return it}
            return null
        }
        fun <T:View> findType(v:View,type:Class<T>):T?{
            if(type.isInstance(v))return type.cast(v)
            if(v is ViewGroup)for(i in 0 until v.childCount)findType(v.getChildAt(i),type)?.let{return it}
            return null
        }
        fun findButton(v:View,label:String):android.widget.Button?{
            if(v is android.widget.Button&&v.text.toString()==label)return v
            if(v is ViewGroup)for(i in 0 until v.childCount)findButton(v.getChildAt(i),label)?.let{return it}
            return null
        }
        fun await(label:String,condition:()->Boolean){
            val deadline=SystemClock.uptimeMillis()+15000
            do{
                inst.waitForIdleSync()
                var ok=false;inst.runOnMainSync{ok=condition()}
                if(ok)return
                SystemClock.sleep(80)
            }while(SystemClock.uptimeMillis()<deadline)
            fail(label)
        }
        try{
            val scan=ProfileCatalog(ctx,ctx.getSystemService(android.content.pm.LauncherApps::class.java)).scan(false)
            val fixture=Workspace().apply{
                check(reconcile(scan.apps.map{(id,items)->
                    val info=items.first()
                    CatalogItem(id,runCatching{info.label.toString()}.getOrDefault(info.componentName.packageName),null)
                }))
            }
            store.save(fixture)
            check(ui.edit().putBoolean("fixedDesktop",true).putBoolean("dockEnabled",false)
                .putBoolean("independentLayout",true).putInt("cellDp",48).putString("orientationMode","PORTRAIT").commit())
            val grant=shell("appwidget grantbind --package "+ctx.packageName+" --user 0")
            id=host.allocateAppWidgetId()
            assertTrue("System binding failed: $grant",manager.bindAppWidgetIdIfAllowed(id,component))
            assertTrue(state.begin(id,component,true));assertTrue(state.complete())
            assertTrue(state.update(WidgetRecord(id,96,true)))
            val home=inst.startActivitySync(Intent(ctx,HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as HomeActivity
            activity=home
            inst.runOnMainSync{
                val shelf=WidgetShelf(home)
                val providers=shelf.providers()
                assertEquals(providers.size,providers.map{it.provider}.toSet().size)
                assertEquals(component,shelf.currentProvider(component)?.provider)
                assertNull(shelf.currentProvider(ComponentName("dp.missing","dp.missing.Widget")))
                val binding=shelf.bindings().single()
                assertEquals(id,binding.record.id)
                assertEquals(WidgetBindingHealth.READY,binding.health)
                assertEquals(component,binding.info?.provider)
                val snapshot=shelf.presentation(listOf(binding))
                assertEquals(snapshot,shelf.presentation())
                assertEquals(WidgetBindingHealth.READY,snapshot.getValue(id).health)
                assertEquals(component.flattenToString(),snapshot.getValue(id).revision?.component)
                assertNull(shelf.info(-1))
            }
            await("Real bound widget appears in shelf"){
                val view=find(home.window.decorView)
                view!=null&&view.isShown&&view.width>0&&view.height>0&&view.parent !is GridLayout
            }
            val before=store.load().children(Workspace.ROOT,Orientation.PORTRAIT,false)
            inst.runOnMainSync{
                assertFalse("New folder occupies slot zero",home.placeWidgetInGrid(id,0))
                assertNull(state.records().single().portraitSlot)
                assertTrue("Free rectangle at slot one",home.placeWidgetInGrid(id,1))
            }
            await("Real host view appears in fixed grid"){
                val view=find(home.window.decorView)
                view!=null&&view.isShown&&view.width>0&&view.height>0&&view.parent is GridLayout
            }
            assertEquals(1,state.records().single().portraitSlot)
            assertEquals(before,store.load().children(Workspace.ROOT,Orientation.PORTRAIT,false))
            assertEquals(component,manager.getAppWidgetInfo(id)?.provider)
            await("Widget options reflect actual host dimensions"){
                val options=manager.getAppWidgetOptions(id)
                options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)>0&&
                    options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)>0
            }
            if(Build.VERSION.SDK_INT>=31){
                await("Responsive widget options contain a positive measured size"){
                    @Suppress("DEPRECATION")
                    val sizes=manager.getAppWidgetOptions(id).get(AppWidgetManager.OPTION_APPWIDGET_SIZES) as? List<*>
                    sizes?.filterIsInstance<android.util.SizeF>()?.any{it.width>0f&&it.height>0f}==true
                }
            }
            // Edit a real host on the actual desktop, not the modal miniature.
            var columns=0
            var desktop:ViewGroup?=null
            var oldFocusability=0
            var oldAccessibility=0
            inst.runOnMainSync{
                val view=requireNotNull(find(home.window.decorView))
                columns=(view.parent as GridLayout).columnCount
                var ancestor:View=view
                while(ancestor.parent is ViewGroup&&ancestor.parent !is android.widget.FrameLayout)ancestor=ancestor.parent as View
                desktop=ancestor as ViewGroup
                oldFocusability=desktop!!.descendantFocusability
                oldAccessibility=desktop!!.importantForAccessibility
                assertTrue(home.startInlineWidgetEdit(id))
                assertEquals(ViewGroup.FOCUS_BLOCK_DESCENDANTS,desktop!!.descendantFocusability)
                assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS,desktop!!.importantForAccessibility)
            }
            await("Inline editor laid out over the desktop"){
                findType(home.window.decorView,WidgetInlineEditorView::class.java)?.width?.let{it>0}==true
            }
            inst.runOnMainSync{
                val editor=requireNotNull(findType(home.window.decorView,WidgetInlineEditorView::class.java))
                val hostView=requireNotNull(find(home.window.decorView))
                val hostOrigin=requireNotNull(WindowHitBounds.origin(home.window.decorView,hostView))
                val origin=requireNotNull(WindowHitBounds.origin(home.window.decorView,editor))
                val x=hostOrigin.first-origin.first+hostView.width/3f
                val y=hostOrigin.second-origin.second+hostView.height/4f
                val step=48*ctx.resources.displayMetrics.density
                val dx=(hostView.parent as GridLayout).width.toFloat()/columns
                var down=0L
                fun event(action:Int,px:Float,py:Float){
                    if(action==android.view.MotionEvent.ACTION_DOWN)down=SystemClock.uptimeMillis()
                    val ev=android.view.MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,px,py,0)
                    try{assertTrue(editor.dispatchTouchEvent(ev))}finally{ev.recycle()}
                }
                event(android.view.MotionEvent.ACTION_DOWN,x,y)
                event(android.view.MotionEvent.ACTION_MOVE,x-dx,y)
                assertFalse("Occupied slot is invalid",editor.valid)
                assertEquals(1,state.records().single().portraitSlot)
                event(android.view.MotionEvent.ACTION_CANCEL,x-dx,y)
                assertTrue(editor.valid)
                assertEquals(1,editor.draft.anchor)
                event(android.view.MotionEvent.ACTION_DOWN,x,y)
                event(android.view.MotionEvent.ACTION_UP,x,y+step)
                assertEquals(1+columns,editor.draft.anchor)
                assertTrue(editor.valid)
                assertEquals("Draft must not persist before Apply",1,state.records().single().portraitSlot)
                requireNotNull(findButton(home.window.decorView,ctx.getString(R.string.widget_inline_apply))).performClick()
            }
            await("Applied widget move updates the real host and durable record"){
                state.records().single().portraitSlot==1+columns&&
                    findType(home.window.decorView,WidgetInlineEditorView::class.java)==null&&
                    find(home.window.decorView)?.let{it.width>0&&it.height>0}==true
            }
            assertEquals(before,store.load().children(Workspace.ROOT,Orientation.PORTRAIT,false))
            inst.runOnMainSync{
                assertEquals(oldFocusability,desktop!!.descendantFocusability)
                assertEquals(oldAccessibility,desktop!!.importantForAccessibility)
                assertTrue(home.returnWidgetToShelf(id))
                assertNull(state.records().single().portraitSlot)
            }
            await("Unpinned host returns to the shelf"){
                find(home.window.decorView)?.let{it.width>0&&it.height>0&&it.parent !is GridLayout}==true
            }
            inst.runOnMainSync{assertTrue(home.placeWidgetInGrid(id,1))}
            // Switch the same binding to scroll mode and create a distant folder.
            inst.runOnMainSync{home.finish()}
            inst.waitForIdleSync()
            activity=null
            val large=store.load()
            val far="folder:qa-widget-scroll"
            assertTrue(large.createFolder(far,"Far scroll QA",Workspace.ROOT))
            assertTrue(large.place(far,Workspace.ROOT,1999,Orientation.PORTRAIT))
            store.save(large)
            check(ui.edit().putBoolean("fixedDesktop",false).commit())
            val scrollHome=inst.startActivitySync(Intent(ctx,HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as HomeActivity
            activity=scrollHome
            await("Real widget retained in virtualized scroll grid"){
                val grid=findScroll(scrollHome.window.decorView)
                val view=find(scrollHome.window.decorView)
                grid!=null&&view!=null&&view.width>0&&grid.visibleCells().isNotEmpty()&&grid.cell(1999)==null
            }
            var initialCells=emptySet<View>()
            var initialHost:AppWidgetHostView?=null
            var originalGrid:WidgetScrollGrid?=null
            inst.runOnMainSync{
                val grid=requireNotNull(findScroll(scrollHome.window.decorView))
                originalGrid=grid
                assertTrue(grid.visibleCells().size<300)
                initialCells=grid.visibleCells().values.toSet()
                initialHost=find(scrollHome.window.decorView)
                grid.scrollTo(0,grid.getChildAt(0).height)
            }
            await("Distant real slot attached without materializing the full grid"){
                val grid=findScroll(scrollHome.window.decorView)
                grid!=null&&grid.cell(1999)?.let{it.width>0&&it.height>0}==true&&
                    grid.visibleCells().size<300&&grid.cell(0)==null
            }
            inst.runOnMainSync{
                val grid=requireNotNull(findScroll(scrollHome.window.decorView))
                assertSame(originalGrid,grid)
                assertTrue("Scroll must reuse at least one actual cell View",grid.visibleCells().values.any{it in initialCells})
                assertTrue(grid.pooledCount() in 0..64)
                assertSame("Widget host must not enter the cell pool",initialHost,find(scrollHome.window.decorView))
            }
            var previousOffset=0
            inst.runOnMainSync{
                val grid=requireNotNull(findScroll(scrollHome.window.decorView))
                previousOffset=grid.scrollY
                assertTrue(previousOffset>0)
                assertTrue(scrollHome.startInlineWidgetEdit(id))
                assertTrue(grid.scrollY<previousOffset)
                requireNotNull(findButton(scrollHome.window.decorView,ctx.getString(android.R.string.cancel))).performClick()
                assertEquals(previousOffset,grid.scrollY)
            }
            assertEquals(1,state.records().single().portraitSlot)
            assertEquals(1999,store.load().get(far)?.portrait)
            assertEquals(component,manager.getAppWidgetInfo(id)?.provider)
            // Real host ID disappearance must not erase the durable placement.
            val lostId=id
            val saved=state.records().single()
            val beforeRecoveryWorkspace=store.load().snapshot()
            inst.runOnMainSync{
                val shelf=WidgetShelf(scrollHome)
                assertNull("A still-owned widget cannot be recovered",shelf.recoveryProvider(id))
                val beforeLoss=shelf.presentation()
                host.deleteAppWidgetId(id)
                assertFalse(id in host.appWidgetIds)
                val afterLoss=shelf.presentation()
                assertNotEquals(beforeLoss,afterLoss)
                assertEquals(WidgetBindingHealth.NOT_OWNED,afterLoss.getValue(id).health)
                assertNull(afterLoss.getValue(id).revision)
                assertNull(shelf.view(id))
                assertEquals(saved,state.records().single())
                assertEquals(component,shelf.recoveryProvider(id)?.provider)
                assertEquals(component.flattenToString(),shelf.savedProviderName(id))
            }
            // Exercise the real production confirmation buttons, not a second
            // implementation of the recovery transaction. The debug provider has
            // no configuration activity; bind permission was granted by this test.
            inst.runOnMainSync{
                val cancel=requireNotNull(scrollHome.recoverWidgetDialog(lostId))
                assertTrue(cancel.isShowing)
                assertEquals(scrollHome.getString(R.string.widget_recover),
                    cancel.getButton(android.content.DialogInterface.BUTTON_POSITIVE).text.toString())
                cancel.getButton(android.content.DialogInterface.BUTTON_NEGATIVE).performClick()
            }
            inst.waitForIdleSync()
            inst.runOnMainSync{
                assertFalse(state.hasPendingMetadata())
                assertEquals(saved,state.records().single())
                assertFalse(lostId in host.appWidgetIds)
            }
            // Stale confirmations must not allocate a new binding after a record edit.
            val changed=saved.copy(landscapeHeight=192)
            inst.runOnMainSync{
                val dialog=requireNotNull(scrollHome.recoverWidgetDialog(lostId))
                assertNotEquals(saved,changed)
                assertTrue(state.update(changed))
                dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()
            }
            inst.waitForIdleSync()
            inst.runOnMainSync{
                assertEquals(changed,state.records().single())
                assertFalse(state.hasPendingMetadata())
                assertEquals(baselineIds,host.appWidgetIds.toSet())
                assertTrue(state.update(saved))
            }
            inst.runOnMainSync{
                val confirm=requireNotNull(scrollHome.recoverWidgetDialog(lostId))
                assertTrue(confirm.isShowing)
                confirm.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()
            }
            await("Confirmed recovery must create and commit a real new binding"){
                val records=state.records()
                records.size==1&&records.single().id!=lostId&&
                    records.single().id in host.appWidgetIds&&!state.hasPendingMetadata()
            }
            id=state.records().single().id
            assertEquals(saved.copy(id=id),state.records().single())
            assertEquals(component,manager.getAppWidgetInfo(id)?.provider)
            assertFalse(lostId in host.appWidgetIds)
            assertNull(state.providerIdentity(lostId))
            assertEquals(component.flattenToString(),state.providerIdentity(id))
            assertEquals(beforeRecoveryWorkspace,store.load().snapshot())
            await("Recovered widget must render a real host view"){
                find(scrollHome.window.decorView)?.let{it.width>0&&it.height>0}==true
            }
            inst.runOnMainSync{
                assertNull(WidgetShelf(scrollHome).recoveryProvider(id))
                scrollHome.finish()
            }
            inst.waitForIdleSync()
            activity=null
            val reopened=inst.startActivitySync(Intent(ctx,HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as HomeActivity
            activity=reopened
            await("Recreated HOME must retain the recovered widget"){
                find(reopened.window.decorView)?.let{it.width>0&&it.height>0}==true
            }
            assertEquals(saved.copy(id=id),state.records().single())
            assertEquals(component,manager.getAppWidgetInfo(id)?.provider)
            assertFalse(state.hasPendingMetadata())
            assertEquals(1999,store.load().get(far)?.portrait)
            android.util.Log.i("DPWidgetRecovery","DP_WIDGET_RECOVERY_PASS old=$lostId new=$id")
        }finally{
            inst.runOnMainSync{activity?.finish()}
            inst.waitForIdleSync()
            // Clean up any new test ID even when recovery fails before assigning id.
            for(testId in host.appWidgetIds.toSet()-baselineIds)host.deleteAppWidgetId(testId)
            shell("appwidget revokebind --package "+ctx.packageName+" --user 0")
            fun restore(prefs:android.content.SharedPreferences,old:Map<String,*>){
                val editor=prefs.edit().clear()
                for((key,value) in old)when(value){
                    is Boolean->editor.putBoolean(key,value)
                    is Int->editor.putInt(key,value)
                    is Long->editor.putLong(key,value)
                    is Float->editor.putFloat(key,value)
                    is String->editor.putString(key,value)
                    is Set<*>->editor.putStringSet(key,value.filterIsInstance<String>().toSet())
                }
                check(editor.commit())
            }
            restore(statePrefs,oldState)
            restore(ui,oldUi)
            store.save(original)
        }
    }
}
