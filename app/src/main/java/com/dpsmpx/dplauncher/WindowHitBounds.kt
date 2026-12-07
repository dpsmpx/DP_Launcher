// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.graphics.RectF
import android.view.View
import android.view.ViewGroup

/** Window-local geometry from the laid-out parent chain, without child AttachInfo
 * or screen-coordinate conversion. The launcher uses translation-only views. */
internal object WindowHitBounds{
    fun origin(decor:View,view:View):Pair<Float,Float>?{
        var node=view
        var x=0f;var y=0f
        while(node!==decor){
            val parent=node.parent as? ViewGroup ?: return null
            x+=node.left+node.translationX-parent.scrollX
            y+=node.top+node.translationY-parent.scrollY
            node=parent
        }
        return x to y
    }
    fun visible(decor:View,view:View):RectF?{
        if(view.width<=0||view.height<=0||view.visibility!=View.VISIBLE)return null
        val (x,y)=origin(decor,view) ?: return null
        val rect=RectF(x,y,x+view.width,y+view.height)
        var node=view
        while(node!==decor){
            val parent=node.parent as? ViewGroup ?: return null
            if(parent.visibility!=View.VISIBLE)return null
            val (px,py)=origin(decor,parent) ?: return null
            // GridView and ScrollView clip scrolling children to the viewport.
            if(parent.clipChildren||parent.clipToPadding||parent===decor){
                val l=if(parent.clipToPadding)parent.paddingLeft else 0
                val t=if(parent.clipToPadding)parent.paddingTop else 0
                val r=if(parent.clipToPadding)parent.paddingRight else 0
                val b=if(parent.clipToPadding)parent.paddingBottom else 0
                if(!rect.intersect(px+l,py+t,px+parent.width-r,py+parent.height-b))return null
            }
            node=parent
        }
        return rect.takeIf{it.intersect(0f,0f,decor.width.toFloat(),decor.height.toFloat())}
    }
}
