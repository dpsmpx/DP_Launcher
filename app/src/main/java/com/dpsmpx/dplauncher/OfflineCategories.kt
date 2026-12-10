// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.Closeable
import java.io.File

internal data class OfflineCategory(val key:String,val en:String,val ru:String)
internal class OfflineCategories private constructor(private val db:SQLiteDatabase?):Closeable {
    private val cache=object:LinkedHashMap<String,OfflineCategory?>(128,0.75f,true){
        override fun removeEldestEntry(eldest:MutableMap.MutableEntry<String,OfflineCategory?>?)=size>2048
    }
    fun find(packageName:String):OfflineCategory? {
        if(cache.containsKey(packageName))return cache[packageName]
        val match=runCatching{
            db?.rawQuery("SELECT c.folder_key,c.label_en,c.label_ru FROM apps a JOIN categories c USING(category_id) WHERE a.package_name=? AND c.key<>'unknown'",arrayOf(packageName))?.use {
                if(it.moveToFirst()) OfflineCategory(it.getString(0),it.getString(1),it.getString(2)) else null
            }
        }.getOrNull()
        cache[packageName]=match
        return match
    }
    override fun close(){db?.close()}
    companion object {
        private val lock=Any()
        fun open(context:Context):OfflineCategories = synchronized(lock){
            val db=runCatching {
                val stamp=context.packageManager.getPackageInfo(context.packageName,0).lastUpdateTime
                val directory=File(context.noBackupFilesDir,"categories").apply{mkdirs()}
                val target=File(directory,"categories-$stamp.sqlite")
                if(!target.isFile){
                    val tmp=File.createTempFile("categories-",".tmp",directory)
                    try {
                        context.assets.open("dp_app_categories.sqlite").use{input->
                            tmp.outputStream().use{output->input.copyTo(output,128*1024)}
                        }
                        check(tmp.renameTo(target))
                    }finally{tmp.delete()}
                    directory.listFiles()?.filter{it!=target&&it.extension=="sqlite"}?.forEach{it.delete()}
                }
                SQLiteDatabase.openDatabase(target.path,null,SQLiteDatabase.OPEN_READONLY).also{
                    try {check(it.version==1)}catch(e:Exception){it.close();target.delete();throw e}
                }
            }.onFailure{android.util.Log.w("DPLauncher","Offline categories unavailable; using Android fallback",it)}.getOrNull()
            OfflineCategories(db)
        }
    }
}
