// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.os.Build
import android.os.Debug
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.CompactCategoryReader
import com.dpsmpx.dplauncher.core.VerifiedCategoryCopy
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.security.MessageDigest

/** Only invoked separately on a disposable emulator with host-generated exact-APK candidates. */
@RunWith(AndroidJUnit4::class)
class CompactCatalogAndroidTest{
    private val tag="DPCompactQA"
    private var runToken=""
    private data class Sample(val wallNs:Long,val threadCpuMs:Long,val processPssKiB:Long)
    private fun measure(action:()->Unit):Sample{
        val start=SystemClock.elapsedRealtimeNanos()
        val cpu=SystemClock.currentThreadTimeMillis()
        action()
        val elapsed=SystemClock.elapsedRealtimeNanos()-start
        val usedCpu=SystemClock.currentThreadTimeMillis()-cpu
        // Process-wide PSS snapshot, NOT isolated reader allocations.
        return Sample(elapsed,usedCpu,Debug.getPss())
    }
    private fun report(label:String,sample:Sample){
        Log.i(tag,"token=$runToken $label wall_ns=${sample.wallNs} thread_cpu_ms=${sample.threadCpuMs} process_pss_kib=${sample.processPssKiB}")
    }
    private fun verifyFile(file:File,manifest:JSONObject){
        assertTrue(file.isFile)
        assertEquals(manifest.getLong("bytes"),file.length())
        val digest=MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered(128*1024).use{input->
            val buffer=ByteArray(128*1024)
            while(true){
                VerifiedCategoryCopy.checkCancelled()
                val count=input.read(buffer)
                if(count<0)break
                check(count>0)
                digest.update(buffer,0,count)
            }
        }
        assertEquals(manifest.getString("sha256"),VerifiedCategoryCopy.hex(digest.digest()))
    }
    private fun rowValue(c:Cursor)=CompactCategoryReader.Value(c.getInt(1),c.getInt(2))
    private fun sqliteOne(db:SQLiteDatabase,key:String)=db.rawQuery(
        "SELECT package_name,category_id,source_id FROM apps WHERE package_name=?",arrayOf(key)).use{
        if(it.moveToFirst())rowValue(it) else null
    }
    private fun sqliteBatch(db:SQLiteDatabase,keys:List<String>):Map<String,CompactCategoryReader.Value>{
        require(keys.isNotEmpty()&&keys.size<=128)
        val marks=keys.joinToString(","){"?"}
        return db.rawQuery("SELECT package_name,category_id,source_id FROM apps WHERE package_name IN ($marks)",keys.toTypedArray()).use{c->
            buildMap{while(c.moveToNext())put(c.getString(0),rowValue(c))}
        }
    }
    private fun verifyJsonRows(db:SQLiteDatabase,sql:String,rows:JSONArray){
        db.rawQuery(sql,null).use{cursor->
            var i=0
            while(cursor.moveToNext()){
                assertTrue("Extra SQLite row in $sql",i<rows.length())
                val row=rows.getJSONArray(i++)
                assertEquals(cursor.columnCount,row.length())
                for(column in 0 until cursor.columnCount){
                    when(cursor.getType(column)){
                        Cursor.FIELD_TYPE_NULL->assertTrue(row.isNull(column))
                        Cursor.FIELD_TYPE_INTEGER->assertEquals(cursor.getLong(column),row.getLong(column))
                        Cursor.FIELD_TYPE_STRING->assertEquals(cursor.getString(column),row.getString(column))
                        else->error("Unsupported metadata cell")
                    }
                }
            }
            assertEquals("Missing SQLite rows in $sql",rows.length(),i)
        }
    }
    private fun verifyMetadata(db:SQLiteDatabase,reader:CompactCategoryReader){
        val metadata=JSONObject(reader.metadata())
        assertEquals(1,metadata.getInt("user_version"))
        verifyJsonRows(db,"SELECT type,name,tbl_name,sql FROM sqlite_master ORDER BY type,name",metadata.getJSONArray("schema"))
        val tables=metadata.getJSONObject("tables")
        val keys=mapOf("sources" to "source_id","categories" to "category_id","fine_classes" to "package_name","metadata" to "key")
        assertEquals(keys.keys,tables.keys().asSequence().toSet())
        for((table,key) in keys)verifyJsonRows(db,"SELECT * FROM $table ORDER BY $key",tables.getJSONArray(table))
    }
    /** Keyset pagination keeps SQLite cursor windows bounded throughout the complete comparison. */
    private fun compareAll(db:SQLiteDatabase,reader:CompactCategoryReader,total:Long){
        var cursor:Cursor?=null
        var last=""
        var count=0L
        fun next():Cursor{
            val current=cursor
            if(current!=null&&current.moveToNext())return current
            current?.close()
            val fresh=db.rawQuery("SELECT package_name,category_id,source_id FROM apps WHERE package_name>? ORDER BY package_name COLLATE BINARY LIMIT 4096",arrayOf(last))
            cursor=fresh
            check(fresh.moveToFirst()){"Compact reader contains excess rows at $count"}
            return fresh
        }
        try{
            val visited=reader.visitRows{row->
                val c=next()
                check(c.getString(0)==row.key&&rowValue(c)==row.value){"Catalog row mismatch at $count"}
                last=row.key
                count++
            }
            assertEquals(total,visited)
            assertEquals(total,count)
            assertFalse(cursor?.moveToNext() ?: false)
            db.rawQuery("SELECT 1 FROM apps WHERE package_name>? LIMIT 1",arrayOf(last)).use{
                assertFalse("SQLite contains additional rows",it.moveToFirst())
            }
        }finally{cursor?.close()}
    }
    private fun sampleKeys(db:SQLiteDatabase,total:Long):List<String>{
        val hits=ArrayList<String>(256)
        val stride=maxOf(1L,total/256)
        // One sequential bounded pass to choose deterministic representative keys.
        var last=""
        var index=0L
        while(hits.size<256){
            var advanced=false
            db.rawQuery("SELECT package_name FROM apps WHERE package_name>? ORDER BY package_name COLLATE BINARY LIMIT 4096",arrayOf(last)).use{c->
                while(c.moveToNext()&&hits.size<256){
                    last=c.getString(0);advanced=true
                    if(index%stride==0L)hits.add(last)
                    index++
                }
            }
            if(!advanced)break
        }
        assertEquals(256,hits.size)
        return hits.flatMap{key->
            var miss=key+".dp_qa_missing"
            if(miss.length>255||sqliteOne(db,miss)!=null)miss="!"+key.take(254)
            assertNull(sqliteOne(db,miss))
            listOf(key,miss)
        }
    }
    private fun trials(label:String,expected:Map<String,CompactCategoryReader.Value>,read:()->Map<String,CompactCategoryReader.Value>){
        // First pass follows setup/full verification, not a cold OS page cache.
        var first:Map<String,CompactCategoryReader.Value>?=null
        val initial=measure{first=read()}
        assertEquals(expected,first)
        report("$label first=1 queries=512",initial)
        repeat(3){pass->
            var result:Map<String,CompactCategoryReader.Value>?=null
            val sample=measure{result=read()}
            assertEquals(expected,result)
            report("$label pass=$pass queries=512",sample)
        }
    }
    @Test fun exactFullCatalogComparison(){
        val args=InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("dpDisposable")=="true"&&args.getString("dpCompactCatalog")=="true")
        assertTrue("Refusing full catalog QA on physical hardware",
            Build.HARDWARE in listOf("ranchu","goldfish")||Build.FINGERPRINT.startsWith("generic"))
        val token=args.getString("dpCompactToken").orEmpty()
        assertTrue("Missing unique QA token",Regex("[0-9a-f]{32}").matches(token))
        runToken=token
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val dir=File(context.cacheDir,"dp-compact-qa")
        val manifest=JSONObject(File(dir,"manifest.json").readText())
        report("installed_apk_verify",measure{verifyFile(File(context.applicationInfo.sourceDir),manifest.getJSONObject("apk"))})
        val source=manifest.getJSONObject("source")
        val count=manifest.getLong("packages")
        assertEquals(1,manifest.getInt("schema"))
        assertTrue(count>=1_000_000L)
        val bundled=context.assets.open("category_manifest.json").use{OfflineCategories.parseManifest(it)}
        assertEquals(source.getString("sha256"),bundled.digest)
        assertEquals(source.getLong("bytes"),bundled.bytes)
        val sqlite=File(dir,"source.sqlite")
        assertFalse(sqlite.exists())
        try{
            report("sqlite_verified_copy bytes=${bundled.bytes}",measure{
                context.assets.open("dp_app_categories.sqlite").use{input->
                    sqlite.outputStream().use{output->
                        VerifiedCategoryCopy.copy(input,output,bundled.bytes,bundled.digest)
                        output.fd.sync()
                    }
                }
            })
            var database:SQLiteDatabase?=null
            report("sqlite_open",measure{database=SQLiteDatabase.openDatabase(sqlite.path,null,SQLiteDatabase.OPEN_READONLY)})
            requireNotNull(database).use{db->
                assertEquals(1,db.version)
                db.rawQuery("SELECT count(*) FROM apps",null).use{c->assertTrue(c.moveToFirst());assertEquals(count,c.getLong(0))}
                val keys=sampleKeys(db,count)
                val expected=keys.mapNotNull{key->sqliteOne(db,key)?.let{key to it}}.toMap()
                assertEquals(256,expected.size)
                trials("sqlite_single",expected){keys.mapNotNull{key->sqliteOne(db,key)?.let{key to it}}.toMap()}
                trials("sqlite_batch",expected){keys.chunked(128).flatMap{sqliteBatch(db,it).entries}.associate{it.key to it.value}}
                // Four distant hit/miss pairs repeated 64 times. This is a
                // synthetic hot working set, not a device usage trace.
                val hot=(0 until 4).flatMap{n->keys.subList(n*128,n*128+2)}
                val repeated=List(64){hot}.flatten()
                assertEquals(512,repeated.size)
                assertEquals(8,repeated.toSet().size)
                val hotExpected=repeated.distinct().mapNotNull{key->sqliteOne(db,key)?.let{key to it}}.toMap()
                assertEquals(4,hotExpected.size)
                trials("sqlite_hot_single",hotExpected){repeated.mapNotNull{key->sqliteOne(db,key)?.let{key to it}}.toMap()}
                trials("sqlite_hot_batch",hotExpected){repeated.chunked(128).flatMap{sqliteBatch(db,it).entries}.associate{it.key to it.value}}
                val candidates=manifest.getJSONArray("candidates")
                assertEquals(3,candidates.length())
                for(i in 0 until candidates.length()){
                    val candidate=candidates.getJSONObject(i)
                    val blockSize=listOf(64,128,512)[i]
                    assertEquals(blockSize,candidate.getInt("block_size"))
                    assertEquals("blocks-$blockSize.bin",candidate.getString("file"))
                    val file=File(dir,"blocks-$blockSize.bin")
                    report("compact_verify size=$blockSize bytes=${file.length()}",measure{verifyFile(file,candidate)})
                    var opened:CompactCategoryReader?=null
                    report("compact_open size=$blockSize",measure{opened=CompactCategoryReader.open(file)})
                    requireNotNull(opened).use{reader->
                        assertEquals(blockSize,reader.blockSize)
                        Log.i(tag,"token=$runToken compact_index size=$blockSize blocks=${reader.blockCount} payload_bytes=${reader.indexPayloadBytes()}")
                        assertEquals(count,reader.packageCount)
                        assertEquals((count+blockSize-1)/blockSize,reader.blockCount.toLong())
                        verifyMetadata(db,reader)
                        report("compact_full_compare size=$blockSize rows=$count",measure{compareAll(db,reader,count)})
                        reader.clearCache()
                        trials("compact_single size=$blockSize",expected){
                            keys.mapNotNull{key->reader.find(key)?.let{key to it}}.toMap()
                        }
                        Log.i(tag,"token=$runToken compact_cache size=$blockSize mode=single blocks=${reader.retainedBlocks()} payload_bytes=${reader.retainedPayloadBytes()}")
                        reader.clearCache()
                        val scatteredBefore=reader.decodedBlocks()
                        trials("compact_batch size=$blockSize",expected){
                            keys.chunked(128).flatMap{reader.findAll(it).entries}.associate{it.key to it.value}
                        }
                        Log.i(tag,"token=$runToken compact_cache size=$blockSize mode=batch blocks=${reader.retainedBlocks()} payload_bytes=${reader.retainedPayloadBytes()} decodes=${reader.decodedBlocks()-scatteredBefore}")
                        reader.clearCache()
                        var before=reader.decodedBlocks()
                        trials("compact_hot_single size=$blockSize",hotExpected){
                            repeated.mapNotNull{key->reader.find(key)?.let{key to it}}.toMap()
                        }
                        Log.i(tag,"token=$runToken compact_hot_cache size=$blockSize mode=single blocks=${reader.retainedBlocks()} payload_bytes=${reader.retainedPayloadBytes()} decodes=${reader.decodedBlocks()-before}")
                        reader.clearCache()
                        before=reader.decodedBlocks()
                        trials("compact_hot_batch size=$blockSize",hotExpected){
                            repeated.chunked(128).flatMap{reader.findAll(it).entries}.associate{it.key to it.value}
                        }
                        Log.i(tag,"token=$runToken compact_hot_cache size=$blockSize mode=batch blocks=${reader.retainedBlocks()} payload_bytes=${reader.retainedPayloadBytes()} decodes=${reader.decodedBlocks()-before}")
                    }
                }
            }
        }finally{sqlite.delete()}
        Log.i(tag,"DP_COMPACT_ANDROID_PASS token=$token api=${Build.VERSION.SDK_INT} rows=$count source_sha=${bundled.digest}")
    }
}
