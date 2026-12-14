// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** A size-local projection of the static preview, independent of the current draft.
 * Float arrays are owned by this projection and read only by its drawing consumer. */
internal class WidgetGridPreviewGeometry(
    width:Int,height:Int,val metrics:GridMetrics,occupied:Set<Int>
){
    init{require(metrics.columns>0&&metrics.rows>0)}
    val unit=minOf(width.toFloat()/metrics.columns,height.toFloat()/metrics.rows).coerceAtLeast(1f)
    val left=(width-unit*metrics.columns)/2
    val top=(height-unit*metrics.rows)/2
    val right=left+unit*metrics.columns
    val bottom=top+unit*metrics.rows
    val lines=FloatArray((metrics.columns+metrics.rows+2)*4).also{out->
        var i=0
        for(column in 0..metrics.columns){
            val x=left+column*unit
            out[i++]=x;out[i++]=top;out[i++]=x;out[i++]=bottom
        }
        for(row in 0..metrics.rows){
            val y=top+row*unit
            out[i++]=left;out[i++]=y;out[i++]=right;out[i++]=y
        }
    }
    val occupiedRects:FloatArray=if(unit<=4f)FloatArray(0) else
        occupied.filter{it in 0 until metrics.capacity}.sorted().let{slots->
            FloatArray(slots.size*4).also{out->
                var i=0
                for(slot in slots){
                    val x=x(slot);val y=y(slot)
                    out[i++]=x+2f;out[i++]=y+2f;out[i++]=x+unit-2f;out[i++]=y+unit-2f
                }
            }
        }
    fun x(slot:Int)=left+slot%metrics.columns*unit
    fun y(slot:Int)=top+slot/metrics.columns*unit
}
