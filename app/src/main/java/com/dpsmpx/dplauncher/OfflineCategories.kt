// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.Closeable
import java.io.File
import java.security.MessageDigest
import org.json.JSONObject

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
                val manifest=context.assets.open("category_manifest.json").bufferedReader().use{JSONObject(it.readText())}
                val digest=manifest.getString("sha256")
                val size=manifest.getLong("bytes")
                require(manifest.getInt("schema")==1&&digest.matches(Regex("[0-9a-f]{64}"))&&size>0)
                val directory=File(context.noBackupFilesDir,"categories").apply{mkdirs()}
                val target=File(directory,"categories-$digest.sqlite")
                if(!target.isFile||target.length()!=size){
                    val tmp=File.createTempFile("categories-",".tmp",directory)
                    try {
                        val md=MessageDigest.getInstance("SHA-256")
                        var written=0L
                        context.assets.open("dp_app_categories.sqlite").use{input->
                            tmp.outputStream().use{output->
                                val buffer=ByteArray(128*1024)
                                while(true){
                                    val count=input.read(buffer)
                                    if(count<0)break
                                    if(count==0)continue
                                    written+=count
                                    check(written<=size)
                                    md.update(buffer,0,count)
                                    output.write(buffer,0,count)
                                }
                                output.fd.sync()
                            }
                        }
                        val actual=md.digest().joinToString(""){ "%02x".format(java.util.Locale.ROOT,it.toInt() and 255) }
                        check(written==size&&actual==digest)
                        check(tmp.renameTo(target))
                    }finally{tmp.delete()}
                }
                val opened=try{
                    SQLiteDatabase.openDatabase(target.path,null,SQLiteDatabase.OPEN_READONLY).also{
                        try {check(it.version==1)}catch(e:Exception){it.close();throw e}
                    }
                }catch(e:Exception){target.delete();throw e}
                directory.listFiles()?.filter{it!=target&&it.extension=="sqlite"}?.forEach{it.delete()}
                opened
            }.onFailure{android.util.Log.w("DPLauncher","Offline categories unavailable; using Android fallback",it)}.getOrNull()
            OfflineCategories(db)
        }
    }
}
