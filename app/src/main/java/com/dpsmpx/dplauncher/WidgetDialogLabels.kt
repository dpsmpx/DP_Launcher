// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import com.dpsmpx.dplauncher.core.*

internal object WidgetDialogLabels{
    fun health(health:WidgetBindingHealth)=when(health){
        WidgetBindingHealth.READY->R.string.widget_health_ready
        WidgetBindingHealth.HOST_UNAVAILABLE->R.string.widget_health_host_unavailable
        WidgetBindingHealth.NOT_OWNED->R.string.widget_health_not_owned
        WidgetBindingHealth.PROVIDER_UNAVAILABLE->R.string.widget_health_provider_unavailable
        WidgetBindingHealth.PROVIDER_CHANGED->R.string.widget_health_provider_changed
    }
    fun unavailableName(context:Context,savedName:String?,health:WidgetBindingHealth)=
        listOfNotNull(savedName,context.getString(this.health(health))).joinToString(" · ")

    fun binding(context:Context,name:String,record:WidgetRecord,orientation:Orientation):String{
        val width=context.getString(if(record.half(orientation))R.string.widget_half_width else R.string.widget_full_width)
        val placement=if(record.slot(orientation)!=null)" · "+context.getString(R.string.widget_grid_requested) else ""
        return "$name · $width$placement"
    }
    fun disambiguate(baseLabels:List<String>,shortNames:List<String>):List<String>{
        require(baseLabels.size==shortNames.size)
        val duplicates=baseLabels.groupingBy{it}.eachCount()
        return baseLabels.mapIndexed{i,label->if((duplicates[label] ?: 0)>1)label+" · "+shortNames[i] else label}
    }
}
