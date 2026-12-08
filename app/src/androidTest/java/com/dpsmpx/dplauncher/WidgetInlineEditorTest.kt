// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.graphics.RectF
import android.os.SystemClock
import android.view.MotionEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WidgetInlineEditorTest{
    @Test fun liveCoordinatesResizeCancelAndScrollOutside(){
        val inst=InstrumentationRegistry.getInstrumentation()
        inst.runOnMainSync{
            val initial=WidgetGridCell(1,13,3,2)
            var top=20f
            var scrolled=0
            val metrics=GridMetrics(6,30,50,0)
            val view=WidgetInlineEditorView(inst.targetContext,initial,true,true,
                {WidgetInlineGeometry(10f,top,600f,RectF(10f,20f,610f,420f),metrics)},
                {delta->scrolled+=delta;top-=delta}){true}
            view.layout(0,0,640,440)
            var down=0L
            fun event(action:Int,x:Float,y:Float){
                if(action==MotionEvent.ACTION_DOWN)down=SystemClock.uptimeMillis()
                val ev=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,x,y,0)
                try{assertTrue(view.dispatchTouchEvent(ev))}finally{ev.recycle()}
            }
            event(MotionEvent.ACTION_DOWN,409f,219f)
            event(MotionEvent.ACTION_MOVE,509f,269f)
            assertEquals(initial.copy(columns=4,rows=3),view.draft)
            event(MotionEvent.ACTION_CANCEL,509f,269f)
            assertEquals(initial,view.draft)
            event(MotionEvent.ACTION_DOWN,50f,350f)
            event(MotionEvent.ACTION_UP,50f,250f)
            assertEquals(100,scrolled)
            assertEquals(initial,view.draft)
            event(MotionEvent.ACTION_DOWN,150f,60f)
            event(MotionEvent.ACTION_UP,250f,110f)
            assertEquals(20,view.draft.anchor)
        }
    }
}
