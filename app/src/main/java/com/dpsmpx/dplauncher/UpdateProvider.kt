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
class UpdateProvider:ContentProvider(){
    companion object{
        fun uri(c:Context,digest:String)=Uri.Builder().scheme("content").authority(c.packageName+".update")
            .appendPath(com.dpsmpx.dplauncher.core.UpdatePolicy.fileName(digest)).build()
    }
    override fun onCreate()=true
    private fun file(uri:Uri):File{
        val name=uri.pathSegments.singleOrNull() ?: throw java.io.FileNotFoundException()
        if(com.dpsmpx.dplauncher.core.UpdatePolicy.fileDigest(name)==null)throw java.io.FileNotFoundException()
        val dir=File(requireNotNull(context).cacheDir,"verified-updates")
        val f=File(dir,name)
        if(!f.isFile||f.canonicalFile.parentFile!=dir.canonicalFile)throw java.io.FileNotFoundException()
        return f
    }
    override fun getType(uri:Uri)="application/vnd.android.package-archive"
    override fun openFile(uri:Uri,mode:String):ParcelFileDescriptor{
        if(mode!="r")throw java.io.FileNotFoundException()
        return ParcelFileDescriptor.open(file(uri),ParcelFileDescriptor.MODE_READ_ONLY)
    }
    override fun query(uri:Uri,projection:Array<out String>?,selection:String?,selectionArgs:Array<out String>?,sortOrder:String?):Cursor{
        val f=file(uri);val cols=projection?.toList() ?: listOf(OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE)
        return MatrixCursor(cols.toTypedArray()).apply{addRow(cols.map{when(it){OpenableColumns.DISPLAY_NAME->"dp-launcher.apk";OpenableColumns.SIZE->f.length();else->null}})}
    }
    override fun insert(uri:Uri,values:ContentValues?):Uri?=throw UnsupportedOperationException()
    override fun update(uri:Uri,values:ContentValues?,selection:String?,selectionArgs:Array<out String>?):Int=throw UnsupportedOperationException()
    override fun delete(uri:Uri,selection:String?,selectionArgs:Array<out String>?):Int=throw UnsupportedOperationException()
}
