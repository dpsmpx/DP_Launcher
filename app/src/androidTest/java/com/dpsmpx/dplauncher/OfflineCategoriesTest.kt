package com.dpsmpx.dplauncher

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OfflineCategoriesTest {
    @Test fun bundledDatabaseOpensAndMatchesExactPackage(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        OfflineCategories.open(context).use { db->
            assertNotNull(db.find("org.fdroid.fdroid"))
            assertNull(db.find("org.fdroid.fdroid.not.a.real.package"))
            assertEquals(db.find("org.fdroid.fdroid"),db.find("org.fdroid.fdroid"))
        }
        val manifest=context.assets.open("category_manifest.json").bufferedReader().use{org.json.JSONObject(it.readText())}
        val file=java.io.File(context.noBackupFilesDir,"categories/categories-"+manifest.getString("sha256")+".sqlite")
        assertTrue(file.isFile)
        assertEquals(manifest.getLong("bytes"),file.length())
        android.database.sqlite.SQLiteDatabase.openDatabase(file.path,null,android.database.sqlite.SQLiteDatabase.OPEN_READONLY).use{db->
            db.rawQuery("SELECT count(*) FROM categories WHERE key='unknown'",null).use{cursor->
                assertTrue(cursor.moveToFirst());assertEquals(0,cursor.getInt(0))
            }
        }
        val modified=file.lastModified()
        OfflineCategories.open(context).use{assertNotNull(it.find("org.fdroid.fdroid"))}
        assertEquals(modified,file.lastModified())
        assertTrue(context.assets.open("category_sources.txt").bufferedReader().use{it.readText()}.contains("F-Droid"))
    }
    @Test fun digestEncodingMatchesReferenceForEveryByte(){
        val bytes=ByteArray(256){it.toByte()}
        val expected=bytes.joinToString(""){"%02x".format(java.util.Locale.ROOT,it.toInt() and 255)}
        assertEquals(expected,OfflineCategories.digestHex(bytes))
        assertEquals("",OfflineCategories.digestHex(byteArrayOf()))
    }
    @Test fun localizedGroupsReuseResourcesAndPreserveFallback(){
        var reads=0
        val labels=CatalogCategoryLabels(true){reads++;it.toString()}
        val music=OfflineCategory("music_audio","Music","Музыка")
        val photo=OfflineCategory("photography","Photo","Фото")
        val game=OfflineCategory("games","Games","Игры")
        assertEquals("media" to R.string.media.toString(),labels.group(music,-1))
        assertSame(labels.group(music,-1),labels.group(photo,-1))
        assertSame(labels.group(photo,-1),labels.group(null,android.content.pm.ApplicationInfo.CATEGORY_AUDIO))
        assertEquals(1,reads)
        assertEquals("games" to R.string.games.toString(),labels.group(game,-1))
        assertSame(labels.group(game,-1),labels.group(null,android.content.pm.ApplicationInfo.CATEGORY_GAME))
        assertEquals(2,reads)
        val custom=OfflineCategory("tools","Tools","Инструменты")
        assertEquals("tools" to "Инструменты",labels.group(custom,android.content.pm.ApplicationInfo.CATEGORY_GAME))
        assertEquals("tools" to "Tools",CatalogCategoryLabels(false){error("not needed")}.group(custom,-1))
        assertNull(labels.group(null,-1))
        assertEquals(2,reads)
    }
    @Test fun lookupCacheBoundsMissesAndDoesNotCacheFailures(){
        val cache=OfflineCategoryCache(2)
        val category=OfflineCategory("tools","Tools","Инструменты")
        var reads=0
        fun known(key:String)=cache.find(key){reads++;category}
        fun absent(key:String)=cache.find(key){reads++;null}
        assertEquals(category,known("a"))
        assertNull(absent("b"))
        assertNull(absent("b"))
        assertEquals(2,reads)
        assertEquals(category,known("a"))
        assertEquals(category,known("c"))
        assertEquals(2,cache.size())
        assertNull(absent("b"))
        assertEquals(4,reads)
        cache.clear()
        assertTrue(runCatching{cache.find("failed"){error("read failure")}}.isFailure)
        assertEquals(0,cache.size())
        assertEquals(category,known("failed"))
    }

    @Test fun batchCachePreservesConfirmedMissesAndRetriesFailedReads(){
        val cache=OfflineCategoryCache(4)
        val tools=OfflineCategory("tools","Tools","Инструменты")
        assertEquals(mapOf("known" to tools),cache.findBatch(listOf("known","missing")){mapOf("known" to tools)})
        assertEquals(mapOf("known" to tools),cache.findBatch(listOf("missing","known")){error("cached keys must not query")})
        assertTrue(runCatching{cache.findBatch(listOf("failed")){error("batch failure")}}.isFailure)
        assertEquals(2,cache.size())
        assertEquals(mapOf("failed" to tools),cache.findBatch(listOf("failed")){mapOf("failed" to tools)})
        cache.findBatch(listOf("other","last")){emptyMap()}
        assertEquals(4,cache.size())
        cache.clear()
        val resolved=cache.findBatch(listOf("during-clear")){
            cache.clear()
            mapOf("during-clear" to tools)
        }
        assertEquals(mapOf("during-clear" to tools),resolved)
        assertEquals(0,cache.size())
        assertTrue(runCatching{cache.findBatch(List(129){it.toString()}){emptyMap()}}.isFailure)
        assertTrue(runCatching{cache.findBatch(listOf("a","a")){emptyMap()}}.isFailure)
    }

    @Test fun allMissBatchReusesEmptyResultAndAvoidsWarmReader(){
        val cache=OfflineCategoryCache()
        val keys=(0 until 128).map{"missing$it"}
        val cold=cache.findBatch(keys){assertEquals(keys,it);emptyMap()}
        val warm=cache.findBatch(keys.reversed()){error("confirmed misses must not query")}
        assertTrue(cold.isEmpty())
        assertSame(cold,warm)
        assertEquals(128,cache.size())
        assertEquals(0,cache.pooledCategoryCount())
    }
    @Test fun mixedWarmAndColdResultsRetainEveryPositive(){
        val cache=OfflineCategoryCache()
        val tools=OfflineCategory("tools","Tools","Инструменты")
        val media=OfflineCategory("media","Media","Медиа")
        cache.find("warm"){tools}
        cache.find("miss"){null}
        val result=cache.findBatch(listOf("warm","miss","cold","newmiss")){
            assertEquals(listOf("cold","newmiss"),it)
            mapOf("cold" to media)
        }
        assertEquals(mapOf("warm" to tools,"cold" to media),result)
        assertEquals(result,cache.findBatch(listOf("newmiss","cold","miss","warm")){error("cached")})
        assertEquals(4,cache.size())
    }
    @Test fun sharedCategoriesReuseExactValuesAcrossSingleAndBatchReads(){
        val cache=OfflineCategoryCache()
        val first=cache.find("a"){OfflineCategory("tools","Tools","Инструменты")}
        val next=cache.find("b"){OfflineCategory("tools","Tools","Инструменты")}
        assertSame(first,next)
        val batch=cache.findBatch(listOf("c","d","missing")){
            mapOf("c" to OfflineCategory("tools","Tools","Инструменты"),
                "d" to OfflineCategory("tools","Other","Инструменты"))
        }
        assertSame(first,batch["c"])
        assertNotSame(first,batch["d"])
        assertEquals("Other",batch["d"]?.en)
        assertFalse(batch.containsKey("missing"))
        assertEquals(2,cache.pooledCategoryCount())
        assertSame(first,cache.find("c"){error("cached")})
    }
    @Test fun categoryPoolIsBoundedAndClearedWithGeneration(){
        val cache=OfflineCategoryCache(100)
        repeat(90){n->cache.find("pkg$n"){OfflineCategory("cat$n","English$n","Русский$n")}}
        assertEquals(90,cache.size())
        assertEquals(64,cache.pooledCategoryCount())
        val old=cache.find("pkg89"){error("cached")}
        cache.clear()
        assertEquals(0,cache.size())
        assertEquals(0,cache.pooledCategoryCount())
        val fresh=cache.find("pkg89"){OfflineCategory("cat89","English89","Русский89")}
        assertEquals(old,fresh)
        assertNotSame(old,fresh)
    }
    @Test fun staleReadsCannotRepopulateCategoryPool(){
        val cache=OfflineCategoryCache(4)
        val category=OfflineCategory("tools","Tools","Инструменты")
        assertSame(category,cache.find("single"){cache.clear();category})
        assertEquals(0,cache.size())
        assertEquals(0,cache.pooledCategoryCount())
        val result=cache.findBatch(listOf("batch")){cache.clear();mapOf("batch" to category)}
        assertSame(category,result["batch"])
        assertEquals(0,cache.size())
        assertEquals(0,cache.pooledCategoryCount())
        assertTrue(runCatching{cache.findBatch(listOf("fail")){error("SQL failure")}}.isFailure)
        assertEquals(0,cache.pooledCategoryCount())
    }
    @Test fun bundledBatchLookupMatchesSingleQueriesAndReusesWarmCache(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val names=listOf("org.fdroid.fdroid","ORG.FDROID.FDROID")+(0 until 260).map{"org.dp.fixture.absent.p"+it}
        OfflineCategories.open(context).use{db->
            val expected=names.mapNotNull{key->db.find(key)?.let{key to it}}.toMap()
            assertNotNull(expected["org.fdroid.fdroid"])
            assertFalse(expected.containsKey("ORG.FDROID.FDROID"))
            OfflineCategories.clearCache()
            val cold=db.findAll(names+names.take(4))
            assertEquals(expected,cold.matches)
            assertEquals(names.size,cold.stats.packages)
            assertEquals(3,cold.stats.batchQueries)
            assertEquals(0,cold.stats.singleQueries)
            assertTrue(cold.stats.available)
            val warm=db.findAll(names.reversed())
            assertEquals(expected,warm.matches)
            assertEquals(0,warm.stats.batchQueries)
            assertEquals(0,warm.stats.singleQueries)
            val empty=db.findAll(emptyList())
            assertTrue(empty.matches.isEmpty())
            assertEquals(0,empty.stats.batchQueries)
        }
    }

    @Test fun cancelledCategoryBatchPropagatesWithoutPublishingPartialResult(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val names=listOf("org.fdroid.fdroid")+(0 until 259).map{"org.dp.fixture.cancel.p"+it}
        OfflineCategories.open(context).use{db->
            OfflineCategories.clearCache()
            var checks=0
            val epoch=com.dpsmpx.dplauncher.core.CatalogScanEpoch()
            val token=epoch.capture()
            val result=runCatching{
                db.findAll(names){
                    checks++
                    // Initial check, 128 input items, before first batch,
                    // then after its completed immutable database results.
                    if(checks==4)epoch.invalidate()
                    epoch.requireCurrent(token)
                }
            }
            assertTrue(result.exceptionOrNull() is com.dpsmpx.dplauncher.core.CatalogScanEpoch.Superseded)
            assertEquals(4,checks)
            // Confirmed results from the completed first batch remain valid;
            // the unvisited keys must still be queried, not cached as misses.
            val remaining=db.findAll(names)
            assertNotNull(remaining.matches["org.fdroid.fdroid"])
            assertEquals(260,remaining.stats.packages)
            assertEquals(2,remaining.stats.batchQueries)
            assertEquals(0,remaining.stats.singleQueries)
            assertEquals(0,db.findAll(names).stats.batchQueries)
        }
    }
    @Test fun cancelledWarmLookupAlsoPropagates(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        OfflineCategories.open(context).use{db->
            val names=listOf("org.fdroid.fdroid","org.dp.fixture.cancel.warm")
            assertNotNull(db.findAll(names).matches[names.first()])
            var checks=0
            val result=runCatching{db.findAll(names){
                if(++checks==3)throw com.dpsmpx.dplauncher.core.CatalogScanEpoch.Superseded()
            }}
            assertTrue(result.exceptionOrNull() is com.dpsmpx.dplauncher.core.CatalogScanEpoch.Superseded)
            assertEquals(3,checks)
            val warm=db.findAll(names)
            assertEquals(0,warm.stats.batchQueries)
            assertNotNull(warm.matches[names.first()])
        }
    }
    @Test fun manifestCacheUsesIdentityAndNeverCachesFailedReads(){
        val cache=OfflineCategories.Companion.ManifestCache()
        val a=Any();val b=Any()
        val manifest=OfflineCategories.Companion.Manifest("a".repeat(64),100)
        var reads=0
        assertEquals(manifest,cache.get(a){reads++;manifest})
        assertEquals(manifest,cache.get(a){error("cached")})
        assertTrue(runCatching{cache.get(b){reads++;error("failed")}}.isFailure)
        assertEquals(manifest,cache.get(a){error("previous successful owner")})
        val next=manifest.copy(bytes=200)
        assertEquals(next,cache.get(b){reads++;next})
        assertEquals(next,cache.get(b){error("cached")})
        assertEquals(3,reads)
    }
    @Test fun manifestParserRejectsInvalidAndOversizedAssets(){
        fun parse(raw:String)=OfflineCategories.parseManifest(raw.byteInputStream())
        val valid=org.json.JSONObject().put("schema",1).put("sha256","a".repeat(64)).put("bytes",123)
        assertEquals(123L,parse(valid.toString()).bytes)
        assertTrue(runCatching{parse(valid.put("schema",2).toString())}.isFailure)
        assertTrue(runCatching{parse(valid.put("schema",1).put("sha256","bad").toString())}.isFailure)
        assertTrue(runCatching{parse(valid.put("sha256","a".repeat(64)).put("bytes",0).toString())}.isFailure)
        assertTrue(runCatching{parse(" ".repeat(64*1024)+valid.put("bytes",123).toString())}.isFailure)
    }
    @Test fun extractionRepairsInvalidSameSizeFileAndRetainsLastGoodOnFailure(){
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val directory=java.io.File(ctx.cacheDir,"category-fixture-"+java.util.UUID.randomUUID()).apply{mkdirs()}
        try{
            val input=java.io.File(directory,"input.sqlite")
            android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(input,null).use{db->
                db.version=1
                db.execSQL("CREATE TABLE categories(category_id INTEGER PRIMARY KEY,key TEXT,folder_key TEXT,label_en TEXT,label_ru TEXT)")
                db.execSQL("CREATE TABLE apps(package_name TEXT PRIMARY KEY,category_id INTEGER)")
                db.execSQL("INSERT INTO categories VALUES(1,'tools','tools','Tools','Инструменты')")
                db.execSQL("INSERT INTO apps VALUES('org.fdroid.fdroid',1)")
            }
            val bytes=input.readBytes()
            val digest=java.security.MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(java.util.Locale.ROOT,it.toInt() and 255)}
            val target=java.io.File(directory,"categories-$digest.sqlite")
            target.writeBytes(ByteArray(bytes.size))
            val unrelated=java.io.File(directory,"unrelated.sqlite").apply{writeText("keep")}
            val orphan=java.io.File(directory,"categories-extract-123.tmp").apply{writeText("incomplete")}
            val unrelatedTemp=java.io.File(directory,"unrelated.tmp").apply{writeText("keep")}
            var opens=0
            fun open()=OfflineCategories.openExtracted(directory,digest,bytes.size.toLong()){opens++;bytes.inputStream()}
            open().use{
                assertTrue(it.extracted);assertEquals("tools",it.find("org.fdroid.fdroid")?.key)
                val phases=requireNotNull(it.extraction)
                assertTrue(listOf(phases.copyMs,phases.syncMs,phases.validateMs,phases.publishMs).all{v->v>=0})
            }
            assertFalse(orphan.exists())
            assertTrue(unrelatedTemp.exists())
            assertArrayEquals(bytes,target.readBytes())
            assertEquals(1,opens)
            open().use{assertFalse(it.extracted);assertNull(it.extraction);assertEquals("tools",it.find("org.fdroid.fdroid")?.key)}
            assertEquals(1,opens)
            val other="b".repeat(64)
            assertTrue(runCatching{OfflineCategories.openExtracted(directory,other,bytes.size.toLong()){bytes.inputStream()}}.isFailure)
            assertArrayEquals(bytes,target.readBytes())
            assertTrue(unrelated.isFile)
            assertTrue(input.isFile)
            assertEquals(listOf("unrelated.tmp"),directory.listFiles().orEmpty().filter{it.extension=="tmp"}.map{it.name})
        }finally{OfflineCategories.clearCache();directory.deleteRecursively()}
    }
}
