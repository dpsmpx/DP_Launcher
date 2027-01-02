// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.view.KeyEvent
import android.view.MotionEvent
import android.widget.AbsListView
import android.widget.ListView

/** Preserve an observed end across IME/data layouts, not just the first resize.
 * Recovery is posted outside AbsListView's layout pass and bounded per loss.
 * Explicit queries and user scrolling invalidate any queued recovery. */
internal class SearchResultList(context:Context):ListView(context){
    // A delayed web response must not take over after manual navigation.
    var navigationVersion = 0L
        private set
    private var resetPending=false
    private var endPinned=false
    private var interacting=false
    private var scrollState=AbsListView.OnScrollListener.SCROLL_STATE_IDLE
    private var layingOut=false
    private var repairsRemaining=MAX_REPAIRS
    private var repairPosted=false
    private val repair=Runnable{
        repairPosted=false
        if(canRepair()&&!reachedEnd()&&repairsRemaining>0){
            repairsRemaining--
            setSelectionFromTop(count-1,0)
        }
    }
    init{
        setOnScrollListener(object:AbsListView.OnScrollListener{
            override fun onScrollStateChanged(view:AbsListView,state:Int){
                scrollState=state
                if(state==AbsListView.OnScrollListener.SCROLL_STATE_TOUCH_SCROLL||state==AbsListView.OnScrollListener.SCROLL_STATE_FLING)releaseEnd()
                else if(!layingOut&&!resetPending&&!interacting&&reachedEnd())observeEnd()
            }
            override fun onScroll(view:AbsListView,first:Int,visible:Int,total:Int){
                // Record the end at the moment it becomes observable, including
                // a selection or scroll that completes before the next layout.
                if(!layingOut&&!resetPending&&!interacting&&isIdle()&&reachedEnd())observeEnd()
            }
        })
    }
    private fun isIdle()=scrollState==AbsListView.OnScrollListener.SCROLL_STATE_IDLE
    private fun cancelRepair(){
        if(repairPosted)removeCallbacks(repair)
        repairPosted=false
    }
    private fun observeEnd(){
        endPinned=true
        repairsRemaining=MAX_REPAIRS
        cancelRepair()
    }
    private fun canRepair()=endPinned&&!resetPending&&!interacting&&isIdle()&&
        isAttachedToWindow&&count>0&&height>paddingTop+paddingBottom
    private fun scheduleRepair(){
        if(!canRepair()||reachedEnd()||repairPosted||repairsRemaining<=0)return
        repairPosted=true
        // requestLayout from inside layout can be consumed by that very pass.
        // Post selection for a later frame instead; never spin on an impossible
        // target or force a scroll after the user changes query or position.
        postOnAnimation(repair)
    }
    fun resetForQuery(){
        releaseEnd()
        resetPending=true
    }
    fun reachedEnd():Boolean=count>0&&childCount>0&&lastVisiblePosition==count-1
    fun hasEndAnchor():Boolean=!resetPending&&!interacting&&isIdle()&&(endPinned||reachedEnd())
    fun preserveEnd(){
        resetPending=false
        observeEnd()
        if(count>0&&!interacting&&isIdle())setSelectionFromTop(count-1,0)
        scheduleRepair()
    }
    fun releaseEnd(){
        endPinned=false
        repairsRemaining=MAX_REPAIRS
        cancelRepair()
    }
    /** A no-op refresh must keep a previously observed end without unnecessary
     * layout when already there, or recover after a pending IME/data layout. */
    fun retainObservedEnd(){
        if(resetPending||interacting||!isIdle())return
        if(reachedEnd())observeEnd()
        else{
            endPinned=true
            scheduleRepair()
        }
    }
    internal fun anchorState()="reset=$resetPending pinned=$endPinned interacting=$interacting scroll=$scrollState reached=${reachedEnd()} repairPosted=$repairPosted repairsRemaining=$repairsRemaining"
    override fun dispatchTouchEvent(event:MotionEvent):Boolean{
        when(event.actionMasked){
            MotionEvent.ACTION_DOWN->{navigationVersion++;interacting=true;releaseEnd()}
            MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL->{interacting=false}
        }
        val handled=super.dispatchTouchEvent(event)
        if((event.actionMasked==MotionEvent.ACTION_UP||event.actionMasked==MotionEvent.ACTION_CANCEL)&&isIdle()&&!resetPending&&reachedEnd())observeEnd()
        return handled
    }
    override fun onGenericMotionEvent(event:MotionEvent):Boolean{
        if(event.actionMasked==MotionEvent.ACTION_SCROLL){navigationVersion++;releaseEnd()}
        return super.onGenericMotionEvent(event)
    }
    private fun firstEnabled(): Int {
        val source = adapter ?: return INVALID_POSITION
        for (i in 0 until source.count) if (source.isEnabled(i)) return i
        return INVALID_POSITION
    }

    /** Arrow navigation must never trigger the query's Enter action. */
    fun focusFirstResult(): Boolean {
        val position = firstEnabled()
        if (position == INVALID_POSITION || !requestFocusFromTouch()) return false
        navigationVersion++
        releaseEnd()
        setSelectionFromTop(position,0)
        return true
    }

    override fun onKeyDown(keyCode:Int,event:KeyEvent):Boolean{
        if (!KeyEvent.isModifierKey(keyCode)) navigationVersion++
        if (keyCode == KeyEvent.KEYCODE_DPAD_UP && event.hasNoModifiers() &&
            isFocused && selectedItemPosition >= 0 && selectedItemPosition == firstEnabled()) {
            val query = rootView.findViewById<android.view.View>(nextFocusUpId)
            if (query != null && query.requestFocus()) return true
        }
        if(keyCode==KeyEvent.KEYCODE_DPAD_UP||keyCode==KeyEvent.KEYCODE_PAGE_UP||keyCode==KeyEvent.KEYCODE_MOVE_HOME)releaseEnd()
        return super.onKeyDown(keyCode,event)
    }
    override fun onLayout(changed:Boolean,l:Int,t:Int,r:Int,b:Int){
        val keepEnd=hasEndAnchor()
        val reset=resetPending
        layingOut=true
        try{super.onLayout(changed,l,t,r,b)}
        finally{layingOut=false;resetPending=false}
        if(!reset&&!interacting&&isIdle()&&count>0&&height>paddingTop+paddingBottom){
            if(reachedEnd())observeEnd()
            else if(keepEnd){endPinned=true;scheduleRepair()}
        }
    }
    override fun onDetachedFromWindow(){
        releaseEnd()
        interacting=false
        scrollState=AbsListView.OnScrollListener.SCROLL_STATE_IDLE
        super.onDetachedFromWindow()
    }
    private companion object{const val MAX_REPAIRS=3}
}
