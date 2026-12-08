// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.widget.ListView

/** Keep an already reached end visible when IME/insets resize the result viewport.
 * Explicit query changes invalidate the old anchor before notifying the adapter. */
internal class SearchResultList(context:Context):ListView(context){
    private var resetPending=false
    fun resetForQuery(){
        resetPending=true
    }
    fun reachedEnd():Boolean=count>0&&childCount>0&&lastVisiblePosition==count-1
    override fun onLayout(changed:Boolean,l:Int,t:Int,r:Int,b:Int){
        val keepEnd=changed&&!resetPending&&reachedEnd()
        resetPending=false
        super.onLayout(changed,l,t,r,b)
        if(keepEnd&&count>0&&!reachedEnd())setSelectionFromTop(count-1,0)
    }
}
