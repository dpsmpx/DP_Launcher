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
    private fun <T:View> find(root:View,type:Class<T>):T?{
        if(type.isInstance(root))return type.cast(root)
        if(root is ViewGroup)for(i in 0 until root.childCount)find(root.getChildAt(i),type)?.let{return it}
        return null
    }
    @Test fun searchFromEmptyCell(){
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
                        if(child.contentDescription==ctx.getString(R.string.empty_cell)&&child.isShown&&child.height>0){
                            val xy=IntArray(2);child.getLocationOnScreen(xy)
                            // Need room for a downward swipe, not a system edge.
                            if(xy[1]+child.height+120<activity.window.decorView.height){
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
                val e=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,x,y+dy,0)
                e.source=android.view.InputDevice.SOURCE_TOUCHSCREEN
                try{inst.sendPointerSync(e)}finally{e.recycle()}
            }
            event(MotionEvent.ACTION_DOWN,0f)
            for(i in 1..5){SystemClock.sleep(25);event(MotionEvent.ACTION_MOVE,distance*i/5)}
            event(MotionEvent.ACTION_UP,distance)
            inst.waitForIdleSync()
            inst.runOnMainSync{assertNotNull("Downward swipe must open search",find(activity.window.decorView,EditText::class.java))}
        }finally{inst.runOnMainSync{activity.finish()}}
    }
}
