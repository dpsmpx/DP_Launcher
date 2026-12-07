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
    private data class Cell(val slot:Int,val x:Float,val y:Float)
    private data class DragFixture(val source:Cell,val destination:Cell?,val down:Long)
    // A GridView may expose measured children before its window is attached or
    // while a new layout is pending. Never send a touch to such stale bounds.
    private fun visibleCell(decor:View,grid:GridView,index:Int):Cell?{
        if(!decor.isAttachedToWindow||!grid.isAttachedToWindow||!grid.isLaidOut||grid.isLayoutRequested)return null
        val child=grid.getChildAt(index) ?: return null
        if(!child.isAttachedToWindow||!child.isLaidOut||child.isLayoutRequested||!child.isShown)return null
        val clipped=android.graphics.Rect()
        if(!child.getLocalVisibleRect(clipped)||clipped.width()<2||clipped.height()<2)return null
        val bounds=android.graphics.Rect(clipped)
        (decor as ViewGroup).offsetDescendantRectToMyCoords(child,bounds)
        val gridBounds=android.graphics.Rect(0,0,grid.width,grid.height)
        decor.offsetDescendantRectToMyCoords(grid,gridBounds)
        if(!bounds.intersect(gridBounds)||!bounds.intersect(0,0,decor.width,decor.height))return null
        val origin=IntArray(2);decor.getLocationOnScreen(origin)
        val x=origin[0]+bounds.exactCenterX()
        val y=origin[1]+bounds.exactCenterY()
        val actual=IntArray(2);child.getLocationOnScreen(actual)
        // Independently cross-check the actual screen bounds rather than accepting
        // a child whose screen position is still (0,0) before attachment/layout.
        if(x<actual[0]+clipped.left||x>=actual[0]+clipped.right||
            y<actual[1]+clipped.top||y>=actual[1]+clipped.bottom)return null
        return Cell(grid.firstVisiblePosition+index,x,y)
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
                    detail="attached=${grid.isAttachedToWindow} laidOut=${grid.isLaidOut} requested=${grid.isLayoutRequested} children=${grid.childCount}"
                    for(i in 0 until grid.childCount){
                        val child=grid.getChildAt(i)
                        val cell=visibleCell(decor,grid,i) ?: continue
                        if(child.contentDescription==label)source=cell
                        if(child.contentDescription==ctx.getString(R.string.empty_cell)&&i>=grid.numColumns&&i<grid.childCount-grid.numColumns){
                            // Keep away from both the automatic edge-scroll zone and
                            // the immediate leftward expanded-drag gesture.
                            destination=cell
                        }
                    }
                    val src=source
                    val dst=destination
                    if(src!=null&&(!needDestination||dst!=null)){
                        val down=SystemClock.uptimeMillis()
                        val e=MotionEvent.obtain(down,down,MotionEvent.ACTION_DOWN,src.x,src.y,0)
                        e.source=android.view.InputDevice.SOURCE_TOUCHSCREEN
                        val origin=IntArray(2);decor.getLocationOnScreen(origin)
                        e.offsetLocation(-origin[0].toFloat(),-origin[1].toFloat())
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
