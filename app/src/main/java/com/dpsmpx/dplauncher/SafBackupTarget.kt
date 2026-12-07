// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import com.dpsmpx.dplauncher.core.BackupNames
import java.util.UUID

/** Explicitly granted SAF tree. No broad storage permission or filesystem path assumptions. */
class SafBackupTarget(private val context:Context,private val tree:Uri){
    private val resolver=context.contentResolver
    private data class Child(val id:String,val name:String,val mime:String)
    private fun document(id:String)=DocumentsContract.buildDocumentUriUsingTree(tree,id)
    private fun children(id:String):List<Child>{
        val uri=DocumentsContract.buildChildDocumentsUriUsingTree(tree,id)
        val columns=arrayOf(Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,Document.COLUMN_MIME_TYPE)
        val cursor=resolver.query(uri,columns,null,null,null) ?: error("Cannot list backup folder")
        return cursor.use{c->
            val result=mutableListOf<Child>()
            while(c.moveToNext())result.add(Child(c.getString(0),c.getString(1),c.getString(2)))
            result
        }
    }
    private fun requireGrant(write:Boolean){
        require(resolver.persistedUriPermissions.any{it.uri==tree&&it.isReadPermission&&(!write||it.isWritePermission)})
    }
    private fun folder(create:Boolean):String?{
        requireGrant(create)
        val root=DocumentsContract.getTreeDocumentId(tree)
        val existing=children(root).filter{it.name=="DP Launcher Backups"&&it.mime==Document.MIME_TYPE_DIR}
        require(existing.size<=1){"Ambiguous backup folder"}
        if(existing.isNotEmpty())return existing.single().id
        if(!create)return null
        val made=DocumentsContract.createDocument(resolver,document(root),Document.MIME_TYPE_DIR,"DP Launcher Backups")
            ?: error("Cannot create backup folder")
        return DocumentsContract.getDocumentId(made)
    }
    data class Copy(val id:String,val name:String){
        val encrypted get()=name.endsWith(".dpb")
        val timestamp get()=BackupNames.timestamp(name) ?: 0L
    }
    /** Browse only completed, unambiguous backup documents; never create folders on read. */
    fun copies():List<Copy>{
        val id=folder(false) ?: return emptyList()
        val candidates=children(id).filter{it.mime!=Document.MIME_TYPE_DIR&&BackupNames.owned(it.name)}
        val unique=BackupNames.listed(candidates.map{it.name}).toSet()
        return candidates.filter{it.name in unique}.sortedByDescending{it.name}.map{Copy(it.id,it.name)}
    }
    fun read(copy:Copy):String{
        // Revalidate the selected identity against current directory contents.
        require(copies().any{it==copy}){"Backup is no longer available"}
        val raw=BackupDocuments(context,WorkspaceStore(context)).read(document(copy.id))
        require(com.dpsmpx.dplauncher.core.BackupCrypto.encrypted(raw)==copy.encrypted){"Backup format mismatch"}
        return raw
    }
    fun write(data:String,encrypted:Boolean,keep:Int,stopped:()->Boolean){
        val id=checkNotNull(folder(true))
        val name="dp-launcher-"+System.currentTimeMillis()+"-"+UUID.randomUUID()+if(encrypted)".dpb" else ".json"
        val bytes=data.toByteArray(Charsets.UTF_8)
        require(bytes.size<=12*1024*1024)
        val temp=DocumentsContract.createDocument(resolver,document(id),"application/octet-stream","dp-launcher-incomplete-"+UUID.randomUUID()+".tmp")
            ?: error("Cannot create document")
        var completed=false
        try{
            (resolver.openOutputStream(temp,"wt") ?: error("Cannot write document")).use{it.write(bytes)}
            check(!stopped())
            val same=(resolver.openInputStream(temp) ?: error("Cannot verify document")).use{input->
                val buffer=ByteArray(8192);var offset=0;var matches=true
                while(true){
                    val n=input.read(buffer);if(n<0)break
                    if(offset+n>bytes.size){matches=false;break}
                    for(i in 0 until n){if(buffer[i]!=bytes[offset+i]){matches=false;break}}
                    if(!matches)break
                    offset+=n
                }
                matches&&offset==bytes.size
            }
            check(same&&!stopped())
            val renamed=checkNotNull(DocumentsContract.renameDocument(resolver,temp,name))
            completed=true
            val saved=children(id).filter{it.mime!=Document.MIME_TYPE_DIR&&BackupNames.owned(it.name)}
            // Some providers silently alter requested names. Do not rotate old copies
            // unless the new completed document can be found under the expected name.
            check(saved.count{it.name==name}==1&&saved.any{it.name==name&&it.id==DocumentsContract.getDocumentId(renamed)})
            val duplicates=saved.groupingBy{it.name}.eachCount()
            val old=BackupNames.expired(saved.map{it.name},keep).toSet()
            for(child in saved){
                if(child.name in old&&duplicates[child.name]==1){
                    check(DocumentsContract.deleteDocument(resolver,document(child.id)))
                }
            }
        }finally{
            if(!completed)runCatching{DocumentsContract.deleteDocument(resolver,temp)}
        }
    }
}
