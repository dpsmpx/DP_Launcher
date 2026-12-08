// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import com.dpsmpx.dplauncher.core.BackupNames
import com.dpsmpx.dplauncher.core.BackupCrypto
import com.dpsmpx.dplauncher.core.BackupTreeWriter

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
        val existing=children(root).filter{it.name=="DP Launcher Backups"}
        require(existing.size<=1&&existing.all{it.mime==Document.MIME_TYPE_DIR}){"Ambiguous backup folder"}
        if(existing.isNotEmpty())return existing.single().id
        if(!create)return null
        val made=DocumentsContract.createDocument(resolver,document(root),Document.MIME_TYPE_DIR,"DP Launcher Backups")
            ?: error("Cannot create backup folder")
        val id=DocumentsContract.getDocumentId(made)
        check(children(root).filter{it.name=="DP Launcher Backups"}.singleOrNull()?.let{it.id==id&&it.mime==Document.MIME_TYPE_DIR}==true)
        return id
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
        val idCounts=candidates.groupingBy{it.id}.eachCount()
        return candidates.filter{it.name in unique&&idCounts[it.id]==1}.sortedByDescending{it.name}.map{Copy(it.id,it.name)}
    }
    fun read(copy:Copy):String{
        require(copies().any{it==copy}){"Backup is no longer available"}
        val raw=BackupDocuments(context,WorkspaceStore(context)).read(document(copy.id))
        require(BackupCrypto.encrypted(raw)==copy.encrypted){"Backup format mismatch"}
        if(!copy.encrypted)BackupDocuments(context,WorkspaceStore(context)).decode(raw)
        return raw
    }
    fun write(data:String,encrypted:Boolean,keep:Int,stopped:()->Boolean){
        requireGrant(true)
        val bytes=data.toByteArray(Charsets.UTF_8)
        require(bytes.size<=BackupTreeWriter.MAX_BYTES&&BackupCrypto.encrypted(data)==encrypted)
        if(!encrypted)BackupDocuments(context,WorkspaceStore(context)).decode(data)
        check(!stopped())
        val folderId=checkNotNull(folder(true))
        val backend=object:BackupTreeWriter.Backend{
            override fun list()=children(folderId).filter{it.mime!=Document.MIME_TYPE_DIR}.map{BackupTreeWriter.Item(it.id,it.name)}
            override fun create(name:String):String{
                requireGrant(true)
                val uri=DocumentsContract.createDocument(resolver,document(folderId),"application/octet-stream",name)
                    ?: error("Cannot create document")
                return DocumentsContract.getDocumentId(uri)
            }
            override fun output(id:String)=resolver.openOutputStream(document(id),"wt") ?: error("Cannot write document")
            override fun input(id:String)=resolver.openInputStream(document(id)) ?: error("Cannot verify document")
            override fun rename(id:String,name:String):String{
                requireGrant(true)
                val renamed=checkNotNull(DocumentsContract.renameDocument(resolver,document(id),name))
                return DocumentsContract.getDocumentId(renamed)
            }
            override fun delete(id:String):Boolean{
                requireGrant(true)
                return DocumentsContract.deleteDocument(resolver,document(id))
            }
        }
        BackupTreeWriter.write(backend,bytes,encrypted,keep,stopped)
    }
}
