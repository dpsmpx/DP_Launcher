// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

internal object WidgetProviderSearch{
    fun matchesPendingResult(pending:Int,returned:Int)=pending>0&&pending==returned
    data class Item(val index:Int,val label:String,val component:String)
    fun filter(items:List<Item>,query:String):List<Int>{
        val tokens=query.trim().lowercase(java.util.Locale.ROOT).split(Regex("\\s+")).filter{it.isNotBlank()}
        if(tokens.isEmpty())return items.map{it.index}
        return items.filter{item->
            val searchable=(item.label+" "+item.component).lowercase(java.util.Locale.ROOT)
            tokens.all{it in searchable}
        }.map{it.index}
    }
}
