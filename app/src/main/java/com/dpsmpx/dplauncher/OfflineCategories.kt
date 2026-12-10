// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.Closeable
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import org.json.JSONObject

internal data class OfflineCategory(val key:String,val en:String,val ru:String)

/** Process-local cache of immutable database results, including confirmed misses.
 * SQL runs outside the cache monitor; exceptions never become cached misses.
 */
internal class OfflineCategoryCache(private val capacity:Int=2048){
    init{require(capacity>0)}
    private val values=object:LinkedHashMap<String,OfflineCategory?>(128,0.75f,true){
        override fun removeEldestEntry(eldest:MutableMap.MutableEntry<String,OfflineCategory?>?)=size>capacity
    }
    private var generation=0L
    fun find(key:String,read:()->OfflineCategory?):OfflineCategory?{
        val before=synchronized(this){
            if(values.containsKey(key))return values[key]
            generation
        }
        val value=read()
        synchronized(this){if(generation==before)values[key]=value}
        return value
    }
    @Synchronized fun clear(){values.clear();generation++}
    @Synchronized fun size()=values.size
}

internal class OfflineCategories private constructor(private val db:SQLiteDatabase?,private val cache:OfflineCategoryCache?):Closeable {
    private var loggedFailure=false
    fun find(packageName:String):OfflineCategory? {
        val database=db ?: return null
        return try{
            requireNotNull(cache).find(packageName){query(database,packageName)}
        }catch(e:Exception){
            if(!loggedFailure){
                loggedFailure=true
                android.util.Log.w("DPLauncher","Category lookup failed; using Android fallback",e)
            }
            null
        }
    }
    override fun close(){db?.close()}
    companion object {
        private val lock=Any()
        private val cacheLock=Any()
        private data class Stamp(val path:String,val bytes:Long,val modified:Long)
        private var stamp:Stamp?=null
        private var sharedCache=OfflineCategoryCache()
        private val filename=Regex("categories-[0-9a-f]{64}\\.sqlite")
        private val shaPattern=Regex("[0-9a-f]{64}")
        private fun query(db:SQLiteDatabase,packageName:String):OfflineCategory? =
            db.rawQuery("SELECT c.folder_key,c.label_en,c.label_ru FROM apps a JOIN categories c USING(category_id) WHERE a.package_name=? AND c.key<>'unknown'",arrayOf(packageName)).use{
                if(it.moveToFirst())OfflineCategory(it.getString(0),it.getString(1),it.getString(2)) else null
            }
        fun clearCache()=synchronized(cacheLock){sharedCache.clear()}
        private fun cacheFor(target:File,replaced:Boolean):OfflineCategoryCache=synchronized(cacheLock){
            val next=Stamp(target.absolutePath,target.length(),target.lastModified())
            if(replaced||stamp!=next){sharedCache.clear();sharedCache=OfflineCategoryCache();stamp=next}
            sharedCache
        }
        private fun validated(file:File):SQLiteDatabase{
            val db=SQLiteDatabase.openDatabase(file.path,null,SQLiteDatabase.OPEN_READONLY)
            try{
                check(db.version==1)
                // This mandatory catalog entry also proves the lookup schema is readable.
                check(query(db,"org.fdroid.fdroid")!=null)
                return db
            }catch(e:Exception){db.close();throw e}
        }
        /** Validate the candidate before atomic replacement. A failed extraction
         * must not remove the last good catalog or unrelated private files.
         */
        internal fun openExtracted(directory:File,digest:String,size:Long,source:()->InputStream):OfflineCategories=synchronized(lock){
            require(shaPattern.matches(digest)&&size>0)
            check(directory.isDirectory||directory.mkdirs())
            val target=File(directory,"categories-$digest.sqlite")
            var opened=if(target.isFile&&target.length()==size)
                runCatching{validated(target)}.getOrNull() else null
            var replaced=false
            if(opened==null){
                val tmp=File.createTempFile("categories-",".tmp",directory)
                try{
                    val md=MessageDigest.getInstance("SHA-256")
                    var written=0L
                    source().use{input->
                        tmp.outputStream().use{output->
                            val buffer=ByteArray(128*1024)
                            while(true){
                                if(Thread.currentThread().isInterrupted)throw InterruptedException()
                                val count=input.read(buffer)
                                if(count<0)break
                                check(count>0&&count.toLong()<=size-written)
                                written+=count
                                md.update(buffer,0,count)
                                output.write(buffer,0,count)
                            }
                            output.fd.sync()
                        }
                    }
                    val actual=md.digest().joinToString(""){ "%02x".format(java.util.Locale.ROOT,it.toInt() and 255) }
                    check(written==size&&actual==digest)
                    validated(tmp).close()
                    check(tmp.renameTo(target))
                    opened=validated(target)
                    replaced=true
                }finally{tmp.delete()}
            }
            val database=requireNotNull(opened)
            val cache=cacheFor(target,replaced)
            directory.listFiles()?.filter{it!=target&&filename.matches(it.name)&&it.isFile}?.forEach{it.delete()}
            OfflineCategories(database,cache)
        }
        fun open(context:Context):OfflineCategories = try{
            val manifest=context.assets.open("category_manifest.json").bufferedReader().use{JSONObject(it.readText())}
            require(manifest.getInt("schema")==1)
            openExtracted(File(context.noBackupFilesDir,"categories"),manifest.getString("sha256"),manifest.getLong("bytes")){
                context.assets.open("dp_app_categories.sqlite")
            }
        }catch(e:Exception){
            if(e is InterruptedException)Thread.currentThread().interrupt()
            android.util.Log.w("DPLauncher","Offline categories unavailable; using Android fallback",e)
            OfflineCategories(null,null)
        }
    }
}
