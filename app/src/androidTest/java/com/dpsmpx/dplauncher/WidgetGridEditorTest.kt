// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WidgetGridEditorTest{
    @Test fun initialInvalidDraftAndDisabledAccessibilityAreExposed(){
        val inst=InstrumentationRegistry.getInstrumentation()
        inst.runOnMainSync{
            val initial=WidgetGridCell(1,13,3,2)
            val view=WidgetGridEditorView(inst.targetContext,GridMetrics(6,8,48,0),
                setOf(13),initial,true,true){13 !in it.slots(6)}
            assertFalse(view.isDraftValid())
            view.isEnabled=false
            val node=view.createAccessibilityNodeInfo()
            assertFalse(node.actionList.any{it.id==R.id.widget_move_down_access})
            node.recycle()
            assertFalse(view.performAccessibilityAction(R.id.widget_move_down_access,null))
            view.isEnabled=true
            assertTrue(view.performAccessibilityAction(R.id.widget_move_down_access,null))
            assertTrue(view.isDraftValid())
        }
    }
    @Test fun accessibilityActionsUseSameValidationAndRespectResizeAxes(){
        val inst=InstrumentationRegistry.getInstrumentation()
        inst.runOnMainSync{
            val initial=WidgetGridCell(1,13,3,2)
            var draft=initial
            var valid=true
            val view=WidgetGridEditorView(inst.targetContext,GridMetrics(6,8,48,0),
                setOf(25),initial,true,false){next->
                draft=next
                25 !in next.slots(6)
            }
            view.onValidityChanged={valid=it}
            val node=view.createAccessibilityNodeInfo()
            assertTrue(node.actionList.any{it.id==R.id.widget_wider})
            assertFalse(node.actionList.any{it.id==R.id.widget_taller})
            node.recycle()
            assertFalse(view.performAccessibilityAction(R.id.widget_taller,null))
            assertTrue(view.performAccessibilityAction(R.id.widget_move_down_access,null))
            assertEquals(19,draft.anchor);assertFalse(valid)
            assertTrue(view.performAccessibilityAction(R.id.widget_move_up_access,null))
            assertEquals(initial,draft);assertTrue(valid)
            assertTrue(view.performAccessibilityAction(R.id.widget_wider,null))
            assertEquals(4,draft.columns)
            assertFalse(view.performAccessibilityAction(R.id.widget_taller,null))
        }
    }
    @Test fun touchMoveResizeCancelAndInvalidPreview(){
        val inst=InstrumentationRegistry.getInstrumentation()
        inst.runOnMainSync{
            val initial=WidgetGridCell(1,13,3,2)
            var draft=initial
            var valid=true
            val view=WidgetGridEditorView(inst.targetContext,GridMetrics(6,8,48,0),
                setOf(25),initial,true,true){next->
                draft=next
                25 !in next.slots(6)
            }
            view.onValidityChanged={valid=it}
            view.measure(View.MeasureSpec.makeMeasureSpec(600,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(800,View.MeasureSpec.EXACTLY))
            view.layout(0,0,600,800)
            var down=0L
            fun event(action:Int,x:Float,y:Float){
                if(action==MotionEvent.ACTION_DOWN)down=SystemClock.uptimeMillis()
                val ev=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,x,y,0)
                try{assertTrue(view.dispatchTouchEvent(ev))}finally{ev.recycle()}
            }
            event(MotionEvent.ACTION_DOWN,150f,250f)
            event(MotionEvent.ACTION_MOVE,150f,350f)
            assertEquals(19,draft.anchor);assertFalse(valid)
            event(MotionEvent.ACTION_CANCEL,150f,350f)
            assertEquals(initial,draft);assertTrue(valid)
            event(MotionEvent.ACTION_DOWN,150f,250f)
            event(MotionEvent.ACTION_UP,250f,250f)
            assertEquals(14,draft.anchor);assertTrue(valid)
            event(MotionEvent.ACTION_DOWN,499f,399f)
            event(MotionEvent.ACTION_UP,599f,499f)
            assertEquals(4,draft.columns);assertEquals(3,draft.rows)
            assertEquals(14,draft.anchor);assertTrue(valid)
        }
    }
}
