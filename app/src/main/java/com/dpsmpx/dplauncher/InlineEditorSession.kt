// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout

/** Main-thread lifetime of one inline editor. No workspace writes or refresh policy.
 * Restore only the original root and scroll owner; invalidate callbacks before detach. */
internal class InlineEditorSession{
    private data class Active(val root:ViewGroup,val surface:FrameLayout,val layer:FrameLayout,
        val accessibility:Int,val focusability:Int,val previousFocus:View?,
        val scroll:View?,val scrollY:Int?)
    private var session:Active?=null
    val active:Boolean get()=session!=null
    fun isCurrent(layer:FrameLayout):Boolean{
        val state=session ?: return false
        return state.layer===layer&&layer.parent===state.surface
    }
    fun open(root:ViewGroup,surface:FrameLayout,layer:FrameLayout,editor:View,
        scroll:View?,originalScroll:Int?):Boolean{
        if(active||layer.parent!=null||editor.parent!==layer)return false
        val state=Active(root,surface,layer,root.importantForAccessibility,
            root.descendantFocusability,root.findFocus(),scroll,originalScroll)
        session=state
        state.previousFocus?.clearFocus()
        root.descendantFocusability=ViewGroup.FOCUS_BLOCK_DESCENDANTS
        root.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        surface.addView(layer,FrameLayout.LayoutParams(-1,-1))
        editor.requestFocus()
        return true
    }
    fun close(currentRoot:ViewGroup?,currentScroll:View?,restoreScroll:Boolean=true){
        val state=session ?: return
        session=null
        (state.layer.parent as? ViewGroup)?.removeView(state.layer)
        state.root.importantForAccessibility=state.accessibility
        state.root.descendantFocusability=state.focusability
        if(restoreScroll&&state.scroll!=null&&state.scroll===currentScroll)
            state.scrollY?.let{state.scroll.scrollTo(0,it)}
        if(currentRoot===state.root)
            state.previousFocus?.takeIf{it.isAttachedToWindow&&it.isShown}?.requestFocus()
    }
}
