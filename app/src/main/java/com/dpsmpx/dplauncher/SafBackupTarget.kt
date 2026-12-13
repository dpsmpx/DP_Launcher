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
    private fun returnedId(uri:Uri,vararg forbidden:String):String{
        // Never reinterpret another provider's document ID inside this tree.
        require(uri.scheme=="content"&&uri.authority==tree.authority){"Unexpected document provider"}
        return DocumentsContract.getDocumentId(uri).also{
            require(it.isNotBlank()&&it !in forbidden){"Invalid returned document ID"}
        }
    }
    private fun children(parentId:String):List<Child>{
        val uri=DocumentsContract.buildChildDocumentsUriUsingTree(tree,parentId)
        val columns=arrayOf(Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,Document.COLUMN_MIME_TYPE)
        val cursor=resolver.query(uri,columns,null,null,null) ?: error("Cannot list backup folder")
        return cursor.use{c->
            val result=mutableListOf<Child>()
            while(c.moveToNext()){
                require(result.size<10000){"Too many documents in backup folder"}
                val id=c.getString(0);val name=c.getString(1);val mime=c.getString(2)
                require(!id.isNullOrBlank()&&id!=DocumentsContract.getTreeDocumentId(tree)&&
                    id!=parentId&&name!=null&&mime!=null){"Invalid document metadata"}
                result.add(Child(id,name,mime))
            }
            result
        }
    }
    private fun requireGrant(write:Boolean){
        require(resolver.persistedUriPermissions.any{it.uri==tree&&it.isReadPermission&&(!write||it.isWritePermission)})
    }
    private fun folder(create:Boolean):String?{
        requireGrant(create)
        val root=DocumentsContract.getTreeDocumentId(tree)
        val before=children(root)
        val existing=before.filter{it.name=="DP Launcher Backups"}
        require(existing.size<=1&&existing.all{it.mime==Document.MIME_TYPE_DIR&&it.id!=root&&before.count{c->c.id==it.id}==1}){"Ambiguous backup folder"}
        if(existing.isNotEmpty())return existing.single().id
        if(!create)return null
        val made=DocumentsContract.createDocument(resolver,document(root),Document.MIME_TYPE_DIR,"DP Launcher Backups")
            ?: error("Cannot create backup folder")
        val id=returnedId(made,root)
        check(id!=root&&before.none{it.id==id}){"Provider reused folder ID"}
        check(children(root).filter{it.name=="DP Launcher Backups"||it.id==id}.singleOrNull()?.let{it.id==id&&it.name=="DP Launcher Backups"&&it.mime==Document.MIME_TYPE_DIR}==true)
        return id
    }
    data class Copy(val id:String,val name:String){
        val encrypted get()=name.endsWith(".dpb")
        val timestamp get()=BackupNames.timestamp(name) ?: 0L
    }
    /** Browse only completed, unambiguous backup documents; never create folders on read. */
    fun copies():List<Copy>{
        val id=folder(false) ?: return emptyList()
        val items=children(id).map{BackupTreeWriter.Item(it.id,it.name,it.mime!=Document.MIME_TYPE_DIR)}
        return BackupTreeWriter.ownedFiles(items).sortedByDescending{it.name}.map{Copy(it.id,it.name)}
    }
    fun read(copy:Copy):String{
        require(copies().any{it==copy}){"Backup is no longer available"}
        requireGrant(false)
        val raw=BackupDocuments(context,WorkspaceStore(context)).read(document(copy.id))
        requireGrant(false)
        require(copies().any{it==copy}){"Backup changed during read"}
        require(BackupCrypto.encrypted(raw)==copy.encrypted){"Backup format mismatch"}
        if(!copy.encrypted)BackupDocuments(context,WorkspaceStore(context)).decode(raw)
        return raw
    }
    fun write(data:String,encrypted:Boolean,keep:Int,stopped:()->Boolean){
        requireGrant(true)
        val bytes=data.toByteArray(Charsets.UTF_8)
        require(bytes.size in 1..BackupTreeWriter.MAX_BYTES&&BackupCrypto.encrypted(data)==encrypted)
        if(!encrypted)BackupDocuments(context,WorkspaceStore(context)).decode(data)
        check(!stopped())
        val folderId=checkNotNull(folder(true))
        val rootId=DocumentsContract.getTreeDocumentId(tree)
        fun requireFolder(write:Boolean){
            requireGrant(write)
            // Do not continue writing or rotating after the selected child folder
            // was replaced, renamed, aliased or became inaccessible.
            check(folder(false)==folderId){"Backup folder changed"}
        }
        val backend=object:BackupTreeWriter.Backend{
            override fun list():List<BackupTreeWriter.Item>{
                requireFolder(false)
                return children(folderId).map{BackupTreeWriter.Item(it.id,it.name,it.mime!=Document.MIME_TYPE_DIR)}
            }
            override fun create(name:String):String{
                requireFolder(true)
                val uri=DocumentsContract.createDocument(resolver,document(folderId),"application/octet-stream",name)
                    ?: error("Cannot create document")
                return returnedId(uri,rootId,folderId)
            }
            override fun output(id:String):java.io.OutputStream{
                requireFolder(true)
                return resolver.openOutputStream(document(id),"wt") ?: error("Cannot write document")
            }
            override fun input(id:String):java.io.InputStream{
                requireFolder(false)
                return resolver.openInputStream(document(id)) ?: error("Cannot verify document")
            }
            override fun rename(id:String,name:String):String{
                requireFolder(true)
                val renamed=checkNotNull(DocumentsContract.renameDocument(resolver,document(id),name))
                return returnedId(renamed,rootId,folderId)
            }
            override fun delete(id:String):Boolean{
                requireFolder(true)
                return DocumentsContract.deleteDocument(resolver,document(id))
            }
        }
        BackupTreeWriter.write(backend,bytes,encrypted,keep,stopped)
    }
}
