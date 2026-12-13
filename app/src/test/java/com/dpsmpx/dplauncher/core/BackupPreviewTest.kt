// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class BackupPreviewTest{
    @Test fun inventoryCountsPersonalAndExcludesSecondaryProfile(){
        val items=listOf(InventoryItem("org.example.one"),InventoryItem("org.example.two","Two"),InventoryItem("org.example.three"))
        val result=BackupPreview.inventory(items,listOf("app:org.example.one","profile:namespace:10:org.example.two","org.example.three"))
        assertEquals(3,result.total);assertEquals(2,result.installed);assertEquals(1,result.missing)
        assertEquals(listOf(items[1]),result.missingPreview)
    }
    @Test fun previewIsBoundedButMissingCountIsCompleteAndStable(){
        val items=(0 until 500).map{InventoryItem("org.example.app$it")}
        val result=BackupPreview.inventory(items,listOf("app:org.example.app0","app:org.example.app499"))
        assertEquals(500,result.total);assertEquals(2,result.installed);assertEquals(498,result.missing)
        assertEquals(items.subList(1,101),result.missingPreview)
    }
    @Test fun emptyAndAllInstalled(){
        assertEquals(BackupPreview.InventorySummary(0,0,0,emptyList()),BackupPreview.inventory(emptyList(),emptyList()))
        val items=listOf(InventoryItem("org.example.app"))
        assertEquals(BackupPreview.InventorySummary(1,1,0,emptyList()),BackupPreview.inventory(items,listOf("app:org.example.app","app:org.example.app")))
    }
    @Test fun restoreCountsOnlyMissingAppsAndPreservesProfileIdentity(){
        fun entry(id:String,kind:Kind)=Entry(id,kind,id,Workspace.ROOT,0,0)
        val entries=listOf(entry("folder:1",Kind.FOLDER),entry("app:one",Kind.APP),entry("app:two",Kind.APP),
            entry("profile:namespace:10:one",Kind.APP),entry("web:one",Kind.WEB),entry("pinned:one",Kind.PINNED))
        val before=entries.toList()
        assertEquals(BackupPreview.RestoreSummary(5,1,2),BackupPreview.restore(entries,setOf("app:one")))
        assertEquals(before,entries)
        assertEquals(BackupPreview.RestoreSummary(0,0,0),BackupPreview.restore(emptyList(),emptySet()))
        assertEquals(BackupPreview.RestoreSummary(5,1,0),BackupPreview.restore(entries,entries.map{it.id}.toSet()))
    }
}
