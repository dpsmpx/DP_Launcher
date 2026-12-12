// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.Closeable
import java.io.File
import java.io.InputStream
import android.os.SystemClock
import com.dpsmpx.dplauncher.core.VerifiedCategoryCopy
import com.dpsmpx.dplauncher.core.DistinctCatalogBatches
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
    // Categories are immutable value objects. Many package IDs share the
    // same category and translations; reuse the whole value (not only key).
    // The small pool is scoped to the cache generation and bounded even
    // when a custom database contains many distinct category values.
    private val poolCapacity=minOf(64,capacity)
    private val categories=object:LinkedHashMap<OfflineCategory,OfflineCategory>(16,0.75f,true){
        override fun removeEldestEntry(eldest:MutableMap.MutableEntry<OfflineCategory,OfflineCategory>?)=size>poolCapacity
    }
    private fun canonical(value:OfflineCategory?):OfflineCategory?=
        value?.let{categories.getOrPut(it){it}}
    private var generation=0L
    fun find(key:String,read:()->OfflineCategory?):OfflineCategory?{
        val before=synchronized(this){
            if(values.containsKey(key))return values[key]
            generation
        }
        val value=read()
        return synchronized(this){
            if(generation!=before)value
            else canonical(value).also{values[key]=it}
        }
    }
    /** One immutable lookup batch. Confirmed misses are stored as null, but a
     * failed reader must not publish any of its pending keys. */
    fun findBatch(keys:List<String>,read:(List<String>)->Map<String,OfflineCategory>):Map<String,OfflineCategory>{
        require(keys.size<=128&&keys.size==keys.toSet().size)
        // Most installed-package batches may be confirmed misses. Only
        // allocate result/pending collections when actually needed.
        var hits:LinkedHashMap<String,OfflineCategory>?=null
        var pending:ArrayList<String>?=null
        fun hit(key:String,value:OfflineCategory){
            val result=hits?:LinkedHashMap<String,OfflineCategory>().also{hits=it}
            result[key]=value
        }
        val before=synchronized(this){
            for(key in keys){
                if(values.containsKey(key))values[key]?.let{hit(key,it)}
                else{
                    val missing=pending?:ArrayList<String>().also{pending=it}
                    missing.add(key)
                }
            }
            generation
        }
        val missing=pending?:return hits?:emptyMap()
        val found=read(missing)
        synchronized(this){
            for(key in missing){
                val value=if(generation==before)canonical(found[key]).also{values[key]=it}else found[key]
                if(value!=null)hit(key,value)
            }
        }
        return hits?:emptyMap()
    }
    @Synchronized fun clear(){values.clear();categories.clear();generation++}
    @Synchronized fun size()=values.size
    @Synchronized internal fun pooledCategoryCount()=categories.size
}

internal class OfflineCategories private constructor(private val db:SQLiteDatabase?,private val cache:OfflineCategoryCache?,
    internal val extracted:Boolean=false,internal val extraction:ExtractionTimings?=null):Closeable {
    internal data class ExtractionTimings(val copyMs:Long,val syncMs:Long,val validateMs:Long,val publishMs:Long,
        val copyCpuMs:Long,val readCalls:Long)
    private var loggedFailure=false
    data class LookupStats(val packages:Int,val batchQueries:Int,val singleQueries:Int,val available:Boolean,
        val openMs:Long=0,val queryMs:Long=0,val projectionMs:Long=0,val extracted:Boolean=false,
        val extraction:ExtractionTimings?=null)
    data class BatchResult(val matches:Map<String,OfflineCategory>,val stats:LookupStats)
    private fun logFailure(e:Exception){
        if(!loggedFailure){
            loggedFailure=true
            android.util.Log.w("DPLauncher","Category lookup failed; using Android fallback",e)
        }
    }
    fun find(packageName:String):OfflineCategory?=findOne(packageName){}
    private fun findOne(packageName:String,onQuery:()->Unit):OfflineCategory? {
        val database=db ?: return null
        return try{
            requireNotNull(cache).find(packageName){onQuery();query(database,packageName)}
        }catch(e:Exception){logFailure(e);null}
    }
    /** Only installed package IDs are looked up. Each SQL statement uses at
     * most 128 bound parameters, including on the oldest supported Android.
     */
    fun findAll(packageNames:Iterable<String>,checkpoint:()->Unit={}):BatchResult{
        val database=db
        val matches=LinkedHashMap<String,OfflineCategory>()
        var batches=0
        var singles=0
        fun checkActive(){
            if(Thread.currentThread().isInterrupted)throw InterruptedException()
            checkpoint()
        }
        val count=DistinctCatalogBatches.visit(packageNames,::checkActive){keys->
            if(database!=null){
                // Only database/cache work belongs inside the catch. A
                // supersession checkpoint must never be treated as a SQL
                // failure or a confirmed negative lookup.
                try{
                    matches.putAll(requireNotNull(cache).findBatch(keys){pending->
                        batches++
                        queryBatch(database,pending)
                    })
                }catch(e:Exception){
                    checkActive()
                    logFailure(e)
                    for(key in keys){
                        checkActive()
                        findOne(key){singles++}?.let{matches[key]=it}
                    }
                }
            }
        }
        return BatchResult(matches,LookupStats(count,batches,singles,database!=null))
    }
    override fun close(){db?.close()}
    companion object {
        private val lock=Any()
        private val cacheLock=Any()
        private data class Stamp(val path:String,val bytes:Long,val modified:Long)
        private var stamp:Stamp?=null
        private var sharedCache=OfflineCategoryCache()
        private val filename=Regex("categories-[0-9a-f]{64}\\.sqlite")
        private val temporary=Regex("categories-(?:extract-)?[0-9]+\\.tmp")
        private val shaPattern=Regex("[0-9a-f]{64}")
        internal data class Manifest(val digest:String,val bytes:Long)
        // The bundled asset is immutable for the running APK. Cache only a
        // successful parse and only for the same AssetManager identity.
        internal class ManifestCache{
            private var owner:java.lang.ref.WeakReference<Any>?=null
            private var value:Manifest?=null
            @Synchronized fun get(assets:Any,read:()->Manifest):Manifest{
                if(owner?.get()===assets)value?.let{return it}
                val next=read()
                owner=java.lang.ref.WeakReference(assets)
                value=next
                return next
            }
        }
        private val manifestCache=ManifestCache()
        internal fun parseManifest(input:InputStream):Manifest{
            val json=JSONObject(String(PrivateStorage.readBounded(input,64*1024),Charsets.UTF_8))
            require(json.getInt("schema")==1)
            val digest=json.getString("sha256")
            val bytes=json.getLong("bytes")
            require(shaPattern.matches(digest)&&bytes>0)
            return Manifest(digest,bytes)
        }
        internal fun digestHex(bytes:ByteArray):String=VerifiedCategoryCopy.hex(bytes)
        private fun query(db:SQLiteDatabase,packageName:String):OfflineCategory? =
            db.rawQuery("SELECT c.folder_key,c.label_en,c.label_ru FROM apps a JOIN categories c USING(category_id) WHERE a.package_name=? AND c.key<>'unknown'",arrayOf(packageName)).use{
                if(it.moveToFirst())OfflineCategory(it.getString(0),it.getString(1),it.getString(2)) else null
            }
        private fun queryBatch(db:SQLiteDatabase,keys:List<String>):Map<String,OfflineCategory>{
            require(keys.isNotEmpty()&&keys.size<=128)
            val marks=keys.joinToString(","){"?"}
            val sql="SELECT a.package_name,c.folder_key,c.label_en,c.label_ru FROM apps a JOIN categories c USING(category_id) WHERE a.package_name IN ($marks) AND c.key<>'unknown'"
            return db.rawQuery(sql,keys.toTypedArray()).use{cursor->
                buildMap{
                    while(cursor.moveToNext())put(cursor.getString(0),
                        OfflineCategory(cursor.getString(1),cursor.getString(2),cursor.getString(3)))
                }
            }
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
            var timings:ExtractionTimings?=null
            if(opened==null){
                // Under the existing process-wide extraction lock. These are
                // only our uncommitted temporary files, never committed catalogs.
                directory.listFiles()?.forEach{if(temporary.matches(it.name)&&it.isFile)it.delete()}
                VerifiedCategoryCopy.checkCancelled()
                // Available space is advisory; the actual write and fsync
                // remain authoritative. Never remove a committed catalog to make room.
                VerifiedCategoryCopy.requireSpace(size,runCatching{android.os.StatFs(directory.path).availableBytes}.getOrNull())
                val tmp=File.createTempFile("categories-extract-",".tmp",directory)
                try{
                    val start=SystemClock.elapsedRealtime()
                    var copyEnd=start
                    var syncEnd=start
                    var copyCpu=0L
                    var reads=0L
                    source().use{input->
                        tmp.outputStream().use{output->
                            val cpuStart=SystemClock.currentThreadTimeMillis()
                            reads=VerifiedCategoryCopy.copy(input,output,size,digest)
                            copyCpu=SystemClock.currentThreadTimeMillis()-cpuStart
                            copyEnd=SystemClock.elapsedRealtime()
                            VerifiedCategoryCopy.checkCancelled()
                            // Do not sync a truncated, overlong or wrong-digest asset.
                            output.fd.sync()
                            syncEnd=SystemClock.elapsedRealtime()
                        }
                    }
                    VerifiedCategoryCopy.checkCancelled()
                    validated(tmp).close()
                    val validatedAt=SystemClock.elapsedRealtime()
                    VerifiedCategoryCopy.checkCancelled()
                    check(tmp.renameTo(target))
                    opened=validated(target)
                    timings=ExtractionTimings(copyEnd-start,syncEnd-copyEnd,validatedAt-syncEnd,
                        SystemClock.elapsedRealtime()-validatedAt,copyCpu,reads)
                    replaced=true
                }finally{tmp.delete()}
            }
            val database=requireNotNull(opened)
            val cache=cacheFor(target,replaced)
            directory.listFiles()?.forEach{if(it!=target&&it.isFile&&(filename.matches(it.name)||temporary.matches(it.name)))it.delete()}
            OfflineCategories(database,cache,replaced,timings)
        }
        fun open(context:Context):OfflineCategories = try{
            val assets=context.assets
            val manifest=manifestCache.get(assets){assets.open("category_manifest.json").use(::parseManifest)}
            openExtracted(File(context.noBackupFilesDir,"categories"),manifest.digest,manifest.bytes){
                assets.open("dp_app_categories.sqlite",android.content.res.AssetManager.ACCESS_STREAMING)
            }
        }catch(e:Exception){
            if(e is InterruptedException)Thread.currentThread().interrupt()
            android.util.Log.w("DPLauncher","Offline categories unavailable; using Android fallback",e)
            OfflineCategories(null,null)
        }
    }
}
