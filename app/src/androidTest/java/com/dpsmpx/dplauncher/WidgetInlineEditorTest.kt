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
    @Test fun initialDraftUsesSameValidationAsLaterChanges(){
        val inst=InstrumentationRegistry.getInstrumentation()
        inst.runOnMainSync{
            val initial=WidgetGridCell(1,13,3,2)
            val metrics=GridMetrics(6,30,50,0)
            val view=WidgetInlineEditorView(inst.targetContext,initial,false,false,
                {WidgetInlineGeometry(0f,0f,600f,RectF(0f,0f,600f,200f),metrics)},
                {}){it.anchor!=13}
            assertFalse(view.valid)
            assertTrue(view.performAccessibilityAction(R.id.widget_move_down_access,null))
            assertTrue(view.valid)
        }
    }
    @Test fun keyboardAndAccessibilityMoveSameDraft(){
        val inst=InstrumentationRegistry.getInstrumentation()
        inst.runOnMainSync{
            val initial=WidgetGridCell(1,13,3,2)
            val metrics=GridMetrics(6,30,50,0)
            val view=WidgetInlineEditorView(inst.targetContext,initial,false,true,
                {WidgetInlineGeometry(10f,20f,600f,RectF(10f,20f,610f,420f),metrics)},
                {}){it.anchor!=19}
            view.layout(0,0,640,440)
            assertTrue(view.isFocusable)
            assertTrue(view.performAccessibilityAction(R.id.widget_move_down_access,null))
            assertEquals(19,view.draft.anchor);assertFalse(view.valid)
            assertTrue(view.performAccessibilityAction(R.id.widget_move_up_access,null))
            assertTrue(view.valid)
            assertFalse(view.performAccessibilityAction(R.id.widget_wider,null))
            assertTrue(view.performAccessibilityAction(R.id.widget_taller,null))
            assertEquals(3,view.draft.rows)
            assertTrue(view.dispatchKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN,android.view.KeyEvent.KEYCODE_DPAD_RIGHT)))
            assertEquals(14,view.draft.anchor)
            val now=SystemClock.uptimeMillis()
            assertTrue(view.dispatchKeyEvent(android.view.KeyEvent(now,now,android.view.KeyEvent.ACTION_DOWN,
                android.view.KeyEvent.KEYCODE_DPAD_UP,0,android.view.KeyEvent.META_SHIFT_ON)))
            assertEquals(2,view.draft.rows)
        }
    }
    @Test fun keyboardBoundaryConsumesArrowAndRevealsOffscreenDraft(){
        val inst=InstrumentationRegistry.getInstrumentation()
        inst.runOnMainSync{
            val initial=WidgetGridCell(1,0,2,2)
            val metrics=GridMetrics(6,30,50,0)
            var top=0f
            var scrolled=0
            val view=WidgetInlineEditorView(inst.targetContext,initial,false,false,
                {WidgetInlineGeometry(0f,top,600f,RectF(0f,0f,600f,150f),metrics)},
                {delta->scrolled+=delta;top-=delta}){true}
            view.layout(0,0,600,150)
            assertTrue(view.isFocusableInTouchMode)
            assertTrue(view.dispatchKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN,android.view.KeyEvent.KEYCODE_DPAD_LEFT)))
            assertEquals(initial,view.draft)
            repeat(3){assertTrue(view.performAccessibilityAction(R.id.widget_move_down_access,null))}
            assertEquals(18,view.draft.anchor)
            assertEquals(100,scrolled)
            assertFalse(view.dispatchKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN,android.view.KeyEvent.KEYCODE_TAB)))
        }
    }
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
