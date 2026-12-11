// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.view.KeyEvent
import android.view.MotionEvent
import android.widget.ListView

/** Preserve an already reached end across multiple IME/data layouts, not just
 * the first resize. Explicit queries and user scrolling release the anchor. */
internal class SearchResultList(context:Context):ListView(context){
    private var resetPending=false
    private var endPinned=false
    private var interacting=false
    fun resetForQuery(){
        endPinned=false
        resetPending=true
    }
    fun reachedEnd():Boolean=count>0&&childCount>0&&lastVisiblePosition==count-1
    fun hasEndAnchor():Boolean=!resetPending&&!interacting&&(endPinned||reachedEnd())
    fun preserveEnd(){
        endPinned=true
        resetPending=false
        if(count>0)setSelectionFromTop(count-1,0)
    }
    fun releaseEnd(){endPinned=false}
    /** A no-op data refresh still has to retain the observed end across
     * pending IME/layout work. Do not schedule layout if already there. */
    fun retainObservedEnd(){
        if(resetPending||interacting)return
        endPinned=true
        if(count>0&&!reachedEnd())setSelectionFromTop(count-1,0)
    }
    internal fun anchorState()="reset=$resetPending pinned=$endPinned interacting=$interacting reached=${reachedEnd()}"
    override fun onTouchEvent(event:MotionEvent):Boolean{
        when(event.actionMasked){
            MotionEvent.ACTION_DOWN->{interacting=true;endPinned=false}
            MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL->{interacting=false}
        }
        return super.onTouchEvent(event)
    }
    override fun onGenericMotionEvent(event:MotionEvent):Boolean{
        if(event.actionMasked==MotionEvent.ACTION_SCROLL)endPinned=false
        return super.onGenericMotionEvent(event)
    }
    override fun onKeyDown(keyCode:Int,event:KeyEvent):Boolean{
        if(keyCode==KeyEvent.KEYCODE_DPAD_UP||keyCode==KeyEvent.KEYCODE_PAGE_UP||keyCode==KeyEvent.KEYCODE_MOVE_HOME)endPinned=false
        return super.onKeyDown(keyCode,event)
    }
    override fun onLayout(changed:Boolean,l:Int,t:Int,r:Int,b:Int){
        val keepEnd=hasEndAnchor()
        val reset=resetPending
        resetPending=false
        super.onLayout(changed,l,t,r,b)
        if(!reset&&!interacting&&count>0&&height>paddingTop+paddingBottom){
            if(keepEnd){
                endPinned=true
                if(!reachedEnd())setSelectionFromTop(count-1,0)
            }else if(reachedEnd())endPinned=true
        }
    }
}
