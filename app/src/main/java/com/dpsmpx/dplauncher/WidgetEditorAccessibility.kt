// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.dpsmpx.dplauncher.core.GridMetrics
import com.dpsmpx.dplauncher.core.WidgetGridCell
import com.dpsmpx.dplauncher.core.WidgetGridDraft

/** The same draft and validation are used by touch, keyboard and accessibility. */
internal class WidgetEditorAccessibility(private val view:View,private val metrics:()->GridMetrics?,
    private val draft:()->WidgetGridCell,private val horizontal:Boolean,private val vertical:Boolean,
    private val valid:()->Boolean,private val update:(WidgetGridCell)->Unit){
    private data class Step(val id:Int,val label:Int,val dx:Int,val dy:Int,val resize:Boolean)
    private val steps=listOf(
        Step(R.id.widget_move_left,R.string.widget_move_left,-1,0,false),
        Step(R.id.widget_move_right,R.string.widget_move_right,1,0,false),
        Step(R.id.widget_move_up_access,R.string.widget_move_up_access,0,-1,false),
        Step(R.id.widget_move_down_access,R.string.widget_move_down_access,0,1,false),
        Step(R.id.widget_narrower,R.string.widget_narrower,-1,0,true),
        Step(R.id.widget_wider,R.string.widget_wider,1,0,true),
        Step(R.id.widget_shorter,R.string.widget_shorter,0,-1,true),
        Step(R.id.widget_taller,R.string.widget_taller,0,1,true))
    private fun supported(step:Step)=!step.resize||(if(step.dx!=0)horizontal else vertical)
    private fun next(step:Step):WidgetGridCell?{
        val m=metrics() ?: return null
        val old=draft()
        if(!supported(step))return null
        return (if(step.resize)WidgetGridDraft.resize(old,m,step.dx,step.dy,horizontal,vertical)
            else WidgetGridDraft.move(old,m,step.dx,step.dy)).takeIf{it!=old}
    }
    private fun description():String{
        val m=metrics() ?: return view.context.getString(R.string.widget_no_space)
        val rect=draft()
        val coordinates=view.context.getString(R.string.widget_grid_coordinates,rect.anchor/m.columns+1,
            rect.anchor%m.columns+1,rect.columns,rect.rows)
        return if(valid())coordinates else coordinates+". "+view.context.getString(R.string.widget_no_space)
    }
    init{
        view.isFocusable=true
        view.isFocusableInTouchMode=true
        view.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_YES
        view.accessibilityDelegate=object:View.AccessibilityDelegate(){
            override fun onInitializeAccessibilityNodeInfo(host:View,info:AccessibilityNodeInfo){
                super.onInitializeAccessibilityNodeInfo(host,info)
                if(Build.VERSION.SDK_INT>=30)info.stateDescription=description()
                else info.contentDescription=listOfNotNull(host.contentDescription?.toString()?.takeIf{it.isNotBlank()},description()).joinToString(". ")
                for(step in steps)if(host.isEnabled&&next(step)!=null)info.addAction(
                    AccessibilityNodeInfo.AccessibilityAction(step.id,host.context.getString(step.label)))
            }
            override fun performAccessibilityAction(host:View,action:Int,args:Bundle?):Boolean{
                val step=steps.firstOrNull{it.id==action}
                    ?: return super.performAccessibilityAction(host,action,args)
                val target=next(step) ?: return false
                if(!host.isEnabled)return false
                update(target);return true
            }
        }
        view.setOnKeyListener{_,code,event->
            if(event.action!=KeyEvent.ACTION_DOWN||!view.isEnabled)return@setOnKeyListener false
            val pair=when(code){
                KeyEvent.KEYCODE_DPAD_LEFT->-1 to 0
                KeyEvent.KEYCODE_DPAD_RIGHT->1 to 0
                KeyEvent.KEYCODE_DPAD_UP->0 to -1
                KeyEvent.KEYCODE_DPAD_DOWN->0 to 1
                else->return@setOnKeyListener false
            }
            val step=steps.firstOrNull{it.dx==pair.first&&it.dy==pair.second&&it.resize==event.isShiftPressed}
                ?: return@setOnKeyListener false
            // Keep arrow keys in the active editor even at a boundary or
            // on a non-resizable axis. Tab remains available for the toolbar.
            if(!supported(step))return@setOnKeyListener true
            val target=next(step) ?: return@setOnKeyListener true
            update(target);true
        }
    }
    fun changed(){
        // Do not announce every raw touch coordinate. Only a changed logical rectangle.
        view.sendAccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED)
    }
}
