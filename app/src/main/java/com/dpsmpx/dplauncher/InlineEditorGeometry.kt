// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.graphics.PointF
import android.graphics.RectF
import android.view.View
import com.dpsmpx.dplauncher.core.GridMetrics

/** Session-local live projection. Recheck ancestry and clipping on every query;
 * reuse the previous read-only snapshot only while all coordinates match. */
internal class InlineEditorGeometry(private val decor:View,private val surface:View,
    private val host:View,private val content:View,private val viewport:View,private val metrics:GridMetrics){
    private val surfaceOrigin=PointF()
    private val contentOrigin=PointF()
    private val visible=RectF()
    private var previous:WidgetInlineGeometry?=null
    fun current():WidgetInlineGeometry?{
        if(host.parent!==content||content.width<=0||
            !WindowHitBounds.originInto(decor,surface,surfaceOrigin)||
            !WindowHitBounds.originInto(decor,content,contentOrigin)||
            !WindowHitBounds.visibleInto(decor,viewport,visible)){
            previous=null
            return null
        }
        visible.offset(-surfaceOrigin.x,-surfaceOrigin.y)
        val left=contentOrigin.x-surfaceOrigin.x
        val top=contentOrigin.y-surfaceOrigin.y
        val width=content.width.toFloat()
        previous?.let{if(it.left==left&&it.top==top&&it.width==width&&it.viewport==visible)return it}
        return WidgetInlineGeometry(left,top,width,RectF(visible),metrics).also{previous=it}
    }
}
