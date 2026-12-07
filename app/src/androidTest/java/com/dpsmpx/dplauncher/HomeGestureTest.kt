// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Intent
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.GridView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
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
                val origin=IntArray(2)
                activity.window.decorView.getLocationOnScreen(origin)
                event.offsetLocation(-origin[0].toFloat(),-origin[1].toFloat())
                activity.dispatchTouchEvent(event)
            }
        }finally{event.recycle()}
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
    @Test fun searchFromEmptyCell(){exercise(false)}
    @Test fun settingsCategoriesFromRightSwipe(){exercise(true)}
    private fun exercise(settingsSwipe:Boolean){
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
                            val xy=IntArray(2);child.getLocationOnScreen(xy)
                            // Need room for a downward swipe, not a system edge.
                            if(xy[1]+child.height+120<activity.window.decorView.height&&xy[0]+child.width+120<activity.window.decorView.width){
                                point=(xy[0]+child.width/2f) to (xy[1]+child.height/2f);break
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
                    category!!.performClick()
                    assertNotNull("Workspace page",findText(activity.window.decorView,ctx.getString(R.string.accessible_preset)))
                    val back=findText(activity.window.decorView,ctx.getString(R.string.settings_back))
                    assertNotNull(back);back!!.performClick()
                    assertNotNull(findText(activity.window.decorView,ctx.getString(R.string.settings_workspace)))
                }else assertNotNull("Downward swipe must open search",find(activity.window.decorView,EditText::class.java))
            }
        }finally{inst.runOnMainSync{activity.finish()}}
    }
    @Test fun cancelledLongPressDragKeepsLayout(){
        val inst=InstrumentationRegistry.getInstrumentation()
        val ctx=inst.targetContext
        val activity=inst.startActivitySync(Intent(ctx,HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try{
            var point:Pair<Float,Float>?=null
            val deadline=SystemClock.uptimeMillis()+15000L
            val folder=ctx.getString(R.string.folder_accessibility,ctx.getString(R.string.new_apps))
            while(point==null&&SystemClock.uptimeMillis()<deadline){
                inst.waitForIdleSync()
                inst.runOnMainSync{
                    val g=find(activity.window.decorView,GridView::class.java)
                    if(g!=null)for(i in 0 until g.childCount){
                        val child=g.getChildAt(i)
                        if(child.isShown&&child.height>0&&child.contentDescription==folder){
                            val xy=IntArray(2);child.getLocationOnScreen(xy)
                            point=(xy[0]+child.width/2f) to (xy[1]+child.height/2f);break
                        }
                    }
                }
                if(point==null)SystemClock.sleep(100)
            }
            val (x,y)=requireNotNull(point){"New folder missing; use fresh emulator"}
            val store=WorkspaceStore(ctx)
            val before=store.encodeWorkspace(store.load())
            val down=SystemClock.uptimeMillis()
            fun event(action:Int,dx:Float,dy:Float){
                val e=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,x+dx,y+dy,0)
                e.source=android.view.InputDevice.SOURCE_TOUCHSCREEN
                dispatch(activity as HomeActivity,e)
            }
            event(MotionEvent.ACTION_DOWN,0f,0f)
            try{
                awaitDrag(activity as HomeActivity)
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
            var source:Pair<Float,Float>?=null
            var destination:Pair<Float,Float>?=null
            var destinationSlot=-1
            val deadline=SystemClock.uptimeMillis()+15000L
            val folder=ctx.getString(R.string.folder_accessibility,ctx.getString(R.string.new_apps))
            while((source==null||destination==null)&&SystemClock.uptimeMillis()<deadline){
                inst.waitForIdleSync()
                inst.runOnMainSync{
                    val g=find(activity.window.decorView,GridView::class.java)
                    if(g!=null)for(i in 0 until g.childCount){
                        val child=g.getChildAt(i)
                        if(!child.isShown||child.height<=0)continue
                        val xy=IntArray(2);child.getLocationOnScreen(xy)
                        val point=(xy[0]+child.width/2f) to (xy[1]+child.height/2f)
                        if(child.contentDescription==folder)source=point
                        if(child.contentDescription==ctx.getString(R.string.empty_cell)&&i>=g.numColumns&&i<g.childCount-g.numColumns){
                            destination=point;destinationSlot=g.firstVisiblePosition+i
                        }
                    }
                }
                if(source==null||destination==null)SystemClock.sleep(100)
            }
            val (x,y)=requireNotNull(source);val (tx,ty)=requireNotNull(destination)
            original=store.load()
            assertFalse(original.locked)
            val down=SystemClock.uptimeMillis()
            fun event(action:Int,px:Float,py:Float){
                val e=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,px,py,0)
                e.source=android.view.InputDevice.SOURCE_TOUCHSCREEN
                dispatch(activity as HomeActivity,e)
            }
            event(MotionEvent.ACTION_DOWN,x,y)
            awaitDrag(activity as HomeActivity)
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
