// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.File
import java.util.UUID

/** Read-only URI grant, limited to randomly named backup exports. */
class BackupShareProvider:ContentProvider(){
    companion object{
        private fun dir(c:Context)=File(c.cacheDir,"shared-backups").apply{mkdirs()}
        fun create(c:Context,raw:String,encrypted:Boolean):Uri{
            val d=dir(c)
            d.listFiles()?.filter{System.currentTimeMillis()-it.lastModified()>86400000L}?.forEach{it.delete()}
            val name=UUID.randomUUID().toString()+if(encrypted)".dpb" else ".json"
            require(com.dpsmpx.dplauncher.core.BackupCrypto.encrypted(raw)==encrypted)
            PrivateStorage.write(android.util.AtomicFile(File(d,name)),raw.toByteArray(Charsets.UTF_8),12*1024*1024)
            return Uri.Builder().scheme("content").authority(c.packageName+".backupshare").appendPath(name).build()
        }
    }
    override fun onCreate()=true
    private fun file(uri:Uri):File{
        val name=uri.pathSegments.singleOrNull() ?: throw java.io.FileNotFoundException()
        if(!name.matches(Regex("[0-9a-f-]{36}\\.(json|dpb)")))throw java.io.FileNotFoundException()
        val d=dir(requireNotNull(context));val f=File(d,name)
        if(!f.isFile||f.canonicalFile.parentFile!=d.canonicalFile)throw java.io.FileNotFoundException()
        return f
    }
    override fun getType(uri:Uri)=if(file(uri).name.endsWith(".dpb"))"application/octet-stream" else "application/json"
    override fun openFile(uri:Uri,mode:String):ParcelFileDescriptor{
        if(mode!="r")throw java.io.FileNotFoundException()
        return ParcelFileDescriptor.open(file(uri),ParcelFileDescriptor.MODE_READ_ONLY)
    }
    override fun query(uri:Uri,projection:Array<out String>?,selection:String?,selectionArgs:Array<out String>?,sortOrder:String?):Cursor{
        val f=file(uri);val cols=projection?.toList() ?: listOf(OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE)
        return MatrixCursor(cols.toTypedArray()).apply{addRow(cols.map{when(it){OpenableColumns.DISPLAY_NAME->"dp-launcher-backup."+f.extension;OpenableColumns.SIZE->f.length();else->null}})}
    }
    override fun insert(uri:Uri,values:ContentValues?):Uri?=throw UnsupportedOperationException()
    override fun update(uri:Uri,values:ContentValues?,selection:String?,selectionArgs:Array<out String>?):Int=throw UnsupportedOperationException()
    override fun delete(uri:Uri,selection:String?,selectionArgs:Array<out String>?):Int=throw UnsupportedOperationException()
}
