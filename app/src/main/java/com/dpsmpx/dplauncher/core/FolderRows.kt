// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** Read-only compact view of a single folder; never changes placement. */
sealed class FolderRow {
    data class Header(val folder:Entry):FolderRow()
    data class Icons(val entries:List<Entry>):FolderRow()
}
object FolderRows {
    fun build(workspace:Workspace,id:String,orientation:Orientation,columns:Int):List<FolderRow>{
        require(columns>0)
        val folder=workspace.get(id)?.takeIf{it.kind==Kind.FOLDER} ?: return emptyList()
        val apps=workspace.folderApps(id,orientation)
        if(apps.isEmpty())return emptyList()
        val result=mutableListOf<FolderRow>(FolderRow.Header(folder))
        apps.chunked(columns).forEach{result.add(FolderRow.Icons(java.util.Collections.unmodifiableList(it)))}
        return java.util.Collections.unmodifiableList(result)
    }
}
