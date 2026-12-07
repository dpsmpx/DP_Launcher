// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** All inputs in physical pixels; preserve at least one app row. */
object WidgetShelfPolicy{
    fun height(width:Int,available:Int,appRow:Int,minWidth:Int,minHeight:Int,preferred:Int,floor:Int,ceiling:Int):Int{
        if(width<=0||available<=0||appRow<=0||minWidth<0||minHeight<0||floor<=0||ceiling<floor)return 0
        if(width<minWidth)return 0
        val limit=minOf(ceiling,available-appRow,available/2)
        val required=maxOf(floor,minHeight)
        if(limit<required)return 0
        return preferred.coerceIn(required,limit)
    }
}
