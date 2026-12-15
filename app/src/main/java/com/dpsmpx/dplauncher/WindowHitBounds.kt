// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.graphics.RectF
import android.graphics.PointF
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
    fun originInto(decor:View,view:View,out:PointF):Boolean{
        out.set(0f,0f)
        var node=view
        var x=0f;var y=0f
        while(node!==decor){
            val parent=node.parent as? ViewGroup ?: return false
            x+=node.left+node.translationX-parent.scrollX
            y+=node.top+node.translationY-parent.scrollY
            node=parent
        }
        out.set(x,y)
        return true
    }
    fun visible(decor:View,view:View):RectF?{
        val out=RectF()
        return if(visibleInto(decor,view,out))out else null
    }
    /** Walk up once, translating the current rectangle into each parent's
     * local coordinates before clipping. No screen location, no per-ancestor
     * origin walk. The caller owns the scratch rectangle and may reuse it. */
    fun visibleInto(decor:View,view:View,out:RectF):Boolean{
        out.setEmpty()
        if(view.width<=0||view.height<=0||view.visibility!=View.VISIBLE)return false
        out.set(0f,0f,view.width.toFloat(),view.height.toFloat())
        var node=view
        while(node!==decor){
            val parent=node.parent as? ViewGroup ?: return false
            if(parent.visibility!=View.VISIBLE)return false
            out.offset(node.left+node.translationX-parent.scrollX,node.top+node.translationY-parent.scrollY)
            if(parent.clipChildren||parent.clipToPadding||parent===decor){
                val l=if(parent.clipToPadding)parent.paddingLeft else 0
                val t=if(parent.clipToPadding)parent.paddingTop else 0
                val r=if(parent.clipToPadding)parent.paddingRight else 0
                val b=if(parent.clipToPadding)parent.paddingBottom else 0
                if(!out.intersect(l.toFloat(),t.toFloat(),(parent.width-r).toFloat(),(parent.height-b).toFloat()))return false
            }
            node=parent
        }
        return out.intersect(0f,0f,decor.width.toFloat(),decor.height.toFloat())&&!out.isEmpty
    }
    fun contains(decor:View,view:View,x:Float,y:Float,scratch:RectF):Boolean=
        visibleInto(decor,view,scratch)&&scratch.contains(x,y)
}
