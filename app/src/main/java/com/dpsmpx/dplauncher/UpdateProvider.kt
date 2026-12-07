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
        fun uri(c:Context)=Uri.Builder().scheme("content").authority(c.packageName+".update").appendPath("dp-launcher.apk").build()
    }
    override fun onCreate()=true
    private fun file(uri:Uri):File{
        if(uri.pathSegments!=listOf("dp-launcher.apk"))throw java.io.FileNotFoundException()
        val f=File(requireNotNull(context).cacheDir,"verified-updates/dp-launcher.apk")
        if(!f.isFile)throw java.io.FileNotFoundException()
        return f
    }
    override fun getType(uri:Uri)="application/vnd.android.package-archive"
    override fun openFile(uri:Uri,mode:String):ParcelFileDescriptor{
        if(mode!="r")throw java.io.FileNotFoundException()
        return ParcelFileDescriptor.open(file(uri),ParcelFileDescriptor.MODE_READ_ONLY)
    }
    override fun query(uri:Uri,projection:Array<out String>?,selection:String?,selectionArgs:Array<out String>?,sortOrder:String?):Cursor{
        val f=file(uri);val cols=projection?.toList() ?: listOf(OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE)
        return MatrixCursor(cols.toTypedArray()).apply{addRow(cols.map{when(it){OpenableColumns.DISPLAY_NAME->f.name;OpenableColumns.SIZE->f.length();else->null}})}
    }
    override fun insert(uri:Uri,values:ContentValues?):Uri?=throw UnsupportedOperationException()
    override fun update(uri:Uri,values:ContentValues?,selection:String?,selectionArgs:Array<out String>?):Int=throw UnsupportedOperationException()
    override fun delete(uri:Uri,selection:String?,selectionArgs:Array<out String>?):Int=throw UnsupportedOperationException()
}
