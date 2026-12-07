// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** Grouped read-only view of a folder subtree; never changes primary placement. */
sealed class FolderRow {
    data class Header(val folder:Entry):FolderRow()
    data class Icons(val entries:List<Entry>):FolderRow()
}
object FolderRows {
    fun build(workspace:Workspace,id:String,orientation:Orientation,columns:Int):List<FolderRow>{
        require(columns>0)
        val root=workspace.get(id)?.takeIf{it.kind==Kind.FOLDER} ?: return emptyList()
        val byParent=workspace.snapshot().groupBy{it.parent}
        val result=mutableListOf<FolderRow>()
        fun visit(folder:Entry){
            val children=byParent[folder.id].orEmpty().filter(workspace::visible).sortedBy{it.slot(orientation)}
            val apps=children.filter{it.kind!=Kind.FOLDER}
            if(apps.isNotEmpty()){
                result.add(FolderRow.Header(folder))
                apps.chunked(columns).forEach{result.add(FolderRow.Icons(it))}
            }
            children.filter{it.kind==Kind.FOLDER}.forEach(::visit)
        }
        visit(root)
        return result
    }
}
