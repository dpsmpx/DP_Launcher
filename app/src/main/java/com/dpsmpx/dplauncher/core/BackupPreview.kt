// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** Read-only projections for backup and inventory confirmation; never reconcile or mutate workspace. */
internal object BackupPreview{
    const val MISSING_PREVIEW_LIMIT=100
    data class InventorySummary(val total:Int,val installed:Int,val missing:Int,val missingPreview:List<InventoryItem>)
    data class RestoreSummary(val items:Int,val folders:Int,val absentApps:Int)
    fun inventory(items:List<InventoryItem>,catalogIds:Collection<String>):InventorySummary{
        val installedPackages=HashSet<String>()
        for(id in catalogIds)if(!ProfileIdentity.secondary(id))installedPackages.add(id.removePrefix("app:"))
        var missing=0
        val preview=ArrayList<InventoryItem>(minOf(items.size,MISSING_PREVIEW_LIMIT))
        for(item in items)if(item.packageName !in installedPackages){
            missing++
            if(preview.size<MISSING_PREVIEW_LIMIT)preview.add(item)
        }
        return InventorySummary(items.size,items.size-missing,missing,preview)
    }
    fun restore(entries:List<Entry>,catalogIds:Set<String>):RestoreSummary{
        var folders=0
        var absentApps=0
        for(entry in entries){
            if(entry.kind==Kind.FOLDER)folders++
            else if(entry.kind==Kind.APP&&entry.id !in catalogIds)absentApps++
        }
        return RestoreSummary(entries.size-folders,folders,absentApps)
    }
}
