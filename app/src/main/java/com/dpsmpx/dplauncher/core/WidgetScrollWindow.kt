// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** Uniform-height scroll rows, with one row of overscan in each direction. */
object WidgetScrollWindow{
    fun rows(columns:Int,minimumRows:Int,lastExclusive:Int):Int=
        GridSlots.desktopCount(columns,minimumRows,lastExclusive)/columns
    fun visibleSlots(columns:Int,rows:Int,rowHeight:Int,scrollY:Int,viewport:Int):IntRange{
        require(columns>0&&rows>0&&rowHeight>0)
        if(viewport<=0)return IntRange.EMPTY
        val first=(scrollY.coerceAtLeast(0)/rowHeight-1).coerceIn(0,rows)
        val last=((scrollY.coerceAtLeast(0).toLong()+viewport-1)/rowHeight+2).coerceIn(0L,rows.toLong()).toInt()
        return first*columns until last*columns
    }
}
