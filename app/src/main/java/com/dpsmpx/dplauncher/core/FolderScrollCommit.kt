// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

internal data class FolderScrollUpdate(val folder:String,val orientation:Orientation,
    val firstId:String?,val index:Int,val offsetDp:Int)

/** Apply independent, locally validated presentation updates on the owning
 * thread, then save at most once. A failed save restores the previous layout.
 * The caller's persistence function keeps its normal durability/backup rules. */
internal object FolderScrollCommit{
    fun apply(workspace:Workspace,updates:List<FolderScrollUpdate>,persist:()->Boolean):Boolean{
        if(updates.isEmpty())return true
        val before=workspace.snapshot()
        val initialized=workspace.initialized
        var changed=false
        for(update in updates){
            if(workspace.rememberFolderScroll(update.folder,update.orientation,update.firstId,update.index,update.offsetDp))changed=true
        }
        if(!changed)return true
        if(persist())return true
        check(workspace.restore(before,initialized))
        return false
    }
}
