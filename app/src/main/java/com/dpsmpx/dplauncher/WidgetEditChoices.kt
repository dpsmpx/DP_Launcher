// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import com.dpsmpx.dplauncher.core.Orientation
import com.dpsmpx.dplauncher.core.WidgetRecord

/** Menu order and eligibility are independent of dialog labels and mutable host state. */
internal enum class WidgetEditAction(val label:Int){
    RECOVER(R.string.widget_recover),HEALTH(R.string.widget_health_title),REMOVE(R.string.widget_remove),
    WIDTH(R.string.widget_width),HEIGHT(R.string.widget_height),PLACE(R.string.widget_grid_place),
    INLINE(R.string.widget_inline_edit),GRID(R.string.widget_grid_edit),SHELF(R.string.widget_grid_shelf),
    UP(R.string.widget_move_up),DOWN(R.string.widget_move_down)
}
internal object WidgetEditChoices{
    val heights=listOf(96,128,160,192,256,320)
    fun actions(available:Boolean,recoverable:Boolean,vertical:Boolean,placed:Boolean,index:Int,count:Int):List<WidgetEditAction>{
        if(index !in 0 until count)return emptyList()
        return buildList{
            if(!available&&recoverable)add(WidgetEditAction.RECOVER)
            if(!available)add(WidgetEditAction.HEALTH)
            add(WidgetEditAction.REMOVE)
            if(available){
                add(WidgetEditAction.WIDTH)
                if(vertical)add(WidgetEditAction.HEIGHT)
                add(WidgetEditAction.PLACE)
                if(placed){add(WidgetEditAction.INLINE);add(WidgetEditAction.GRID);add(WidgetEditAction.SHELF)}
            }
            if(index>0)add(WidgetEditAction.UP)
            if(index<count-1)add(WidgetEditAction.DOWN)
        }
    }
    fun current(opened:WidgetRecord,live:WidgetRecord?,openedOrientation:Orientation,currentOrientation:Orientation)=
        opened==live&&openedOrientation==currentOrientation
    fun widthAt(index:Int)=when(index){0->false;1->true;else->null}
    fun heightAt(index:Int)=heights.getOrNull(index)
}
