// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.WallpaperDsl
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WallpaperLibraryTest{
    @Test fun legacyImageMigrationRetainsInactiveScriptsAndDoesNotOverwriteIndependentSlots(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val library=WallpaperLibrary(context)
        val ui=DpWallpaperSettings.prefs(context)
        val meta=context.getSharedPreferences("wallpaper-library",android.content.Context.MODE_PRIVATE)
        val previous=ui.getString(DslImageStore.GENERATION,null)
        val generation=DslImageStore.newGeneration()
        val legacy=library.saveScript(null,"QA legacy inactive",WallpaperDsl.EXAMPLE)
        val independent=library.saveScript(null,"QA independent",WallpaperDsl.EXAMPLE)
        val png=WallpaperQaFixtures.png()
        try{
            check(ui.edit().putString(DslImageStore.GENERATION,generation).commit())
            check(meta.edit().remove("images."+legacy.id).commit())
            DslImageStore.save(context,1,png,generation)
            DslImageStore.save(context,2,png,independent.id)
            library.migrateLegacyImages()
            assertArrayEquals(png,DslImageStore.bytes(context,1,legacy.id))
            assertNull(DslImageStore.bytes(context,1,independent.id))
            assertArrayEquals(png,DslImageStore.bytes(context,2,independent.id))
            DslImageStore.deleteGeneration(context,generation)
            library.migrateLegacyImages()
            assertArrayEquals(png,DslImageStore.bytes(context,1,legacy.id))
        }finally{
            check(ui.edit().apply{if(previous==null)remove(DslImageStore.GENERATION)else putString(DslImageStore.GENERATION,previous)}.commit())
            DslImageStore.deleteGeneration(context,generation)
            library.deleteScript(legacy.id);library.deleteScript(independent.id)
        }
    }

    @Test fun thumbnailQueueDropsRecycledRowsBeforeDecoding(){
        val inst=InstrumentationRegistry.getInstrumentation()
        val context=inst.targetContext
        val started=java.util.concurrent.CountDownLatch(1)
        val release=java.util.concurrent.CountDownLatch(1)
        val finalDecoded=java.util.concurrent.CountDownLatch(1)
        val seen=java.util.concurrent.CopyOnWriteArrayList<String>()
        val ids=(0..30).map{it.toString()}
        lateinit var adapter:WallpaperVideoThumbnails
        try{
            inst.runOnMainSync{
                adapter=WallpaperVideoThumbnails(context,ids,ids){id->
                    seen.add(id)
                    if(id=="0"){started.countDown();release.await(5,java.util.concurrent.TimeUnit.SECONDS)}
                    if(id=="30")finalDecoded.countDown()
                    android.graphics.Bitmap.createBitmap(4,4,android.graphics.Bitmap.Config.ARGB_8888)
                }
                val parent=android.widget.LinearLayout(context)
                var row=adapter.getView(0,null,parent)
                for(i in 1..30)row=adapter.getView(i,row,parent)
            }
            assertTrue(started.await(5,java.util.concurrent.TimeUnit.SECONDS))
            release.countDown()
            assertTrue(finalDecoded.await(5,java.util.concurrent.TimeUnit.SECONDS))
            assertEquals(listOf("0","30"),seen.toList())
        }finally{
            release.countDown()
            inst.runOnMainSync{adapter.close()}
        }
    }

    @Test fun interruptedLibraryImportRecoversOnlyStagedResources(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val library=WallpaperLibrary(context)
        val existing=library.saveScript(null,"QA recovery existing",WallpaperDsl.EXAMPLE)
        val png=WallpaperQaFixtures.png()
        DslImageStore.save(context,1,png,existing.id)
        val candidate=DslImageStore.newGeneration()
        val video=DslImageStore.newGeneration()
        try{
            library.beginImport(setOf(video),setOf(candidate))
            DslImageStore.save(context,1,png,candidate)
            VideoWallpaperStore.stage(context,VideoWallpaperTest().fixture().inputStream(),video)
            assertFalse(video in library.videos())
            assertFalse(library.scripts().any{it.id==candidate})
            WallpaperLibrary(context).recoverImport()
            assertFalse(DslImageStore.generationExists(context,candidate))
            assertFalse(VideoWallpaperStore.file(context,video).exists())
            assertArrayEquals(png,DslImageStore.bytes(context,1,existing.id))
            assertTrue(library.scripts().contains(existing))
            assertTrue(WallpaperLibrary.pendingVideoIds(context).isEmpty())
            library.recoverImport()
        }finally{
            library.recoverImport()
            library.deleteScript(existing.id)
        }
    }

    @Test fun scriptThumbnailIsStaticAndBounded(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val library=WallpaperLibrary(context)
        val item=library.saveScript(null,"QA thumbnail","DPW 1\nbackground #FF0000 #FF0000")
        try{
            val bitmap=requireNotNull(WallpaperScriptThumbnails.render(context,item))
            try{
                assertEquals(120,bitmap.width);assertEquals(160,bitmap.height)
                val color=bitmap.getPixel(60,80)
                assertTrue(android.graphics.Color.red(color)>200)
                assertTrue(android.graphics.Color.green(color)<30)
            }finally{bitmap.recycle()}
        }finally{library.deleteScript(item.id)}
    }

    @Test fun archiveV2ImagesMergeAndMalformedEntryRollsBack(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val library=WallpaperLibrary(context)
        val before=library.scripts()
        val bitmap=android.graphics.Bitmap.createBitmap(4,4,android.graphics.Bitmap.Config.ARGB_8888)
        val png=try{
            bitmap.eraseColor(android.graphics.Color.MAGENTA)
            java.io.ByteArrayOutputStream().use{out->assertTrue(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out));out.toByteArray()}
        }finally{bitmap.recycle()}
        val old="a".repeat(32)
        fun archive(schema:Int=2,broken:Boolean=false,sizeDelta:Int=0,missing:Boolean=false):ByteArray{
            val out=java.io.ByteArrayOutputStream()
            java.util.zip.ZipOutputStream(out).use{zip->
                val script=org.json.JSONObject().put("name","QA v2").put("source",WallpaperDsl.EXAMPLE)
                if(schema==2)script.put("id",old).put("images",org.json.JSONArray().put(org.json.JSONObject().put("slot",2).put("size",png.size+sizeDelta)))
                val root=org.json.JSONObject().put("type","dp-wallpaper-library").put("schema",schema)
                    .put("scripts",org.json.JSONArray().put(script)).put("videos",org.json.JSONArray())
                zip.putNextEntry(java.util.zip.ZipEntry("manifest.json"));zip.write(root.toString().toByteArray());zip.closeEntry()
                if(schema==2){
                    if(!missing){
                        zip.putNextEntry(java.util.zip.ZipEntry("images/$old/2.bin"));zip.write(png);zip.closeEntry()
                    }
                    if(broken){
                        zip.putNextEntry(java.util.zip.ZipEntry("unexpected"));zip.write(1);zip.closeEntry()
                    }
                }
            }
            return out.toByteArray()
        }
        val importer=WallpaperLibraryArchive(context)
        for(invalid in listOf(archive(broken=true),archive(sizeDelta=1),archive(sizeDelta=-1),archive(missing=true))){
            assertTrue(runCatching{importer.read(invalid.inputStream())}.isFailure)
            assertEquals(before,library.scripts())
            assertTrue(WallpaperLibrary.pendingVideoIds(context).isEmpty())
        }
        val result=importer.read(archive().inputStream())
        val legacy=importer.read(archive(schema=1).inputStream())
        try{
            val id=result.scripts.single()
            assertNotEquals(old,id)
            assertArrayEquals(png,DslImageStore.bytes(context,2,library.ensureImages(id)))
            assertNull(DslImageStore.bytes(context,1,id))
            assertNull(DslImageStore.bytes(context,2,library.ensureImages(legacy.scripts.single())))
            assertTrue(library.scripts().containsAll(before))
        }finally{(result.scripts+legacy.scripts).forEach{library.deleteScript(it)}}
    }

    @Test fun scriptImageSlotsAreIndependentAndCopied(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val library=WallpaperLibrary(context)
        val first=library.saveScript(null,"QA images A",WallpaperDsl.EXAMPLE)
        val second=library.saveScript(null,"QA images B",WallpaperDsl.EXAMPLE)
        var copy:WallpaperLibrary.Script?=null
        fun png(color:Int):ByteArray{
            val bitmap=android.graphics.Bitmap.createBitmap(4,4,android.graphics.Bitmap.Config.ARGB_8888)
            return try{
                bitmap.eraseColor(color)
                java.io.ByteArrayOutputStream().use{out->assertTrue(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out));out.toByteArray()}
            }finally{bitmap.recycle()}
        }
        try{
            val red=png(android.graphics.Color.RED);val blue=png(android.graphics.Color.BLUE)
            DslImageStore.save(context,1,red,library.ensureImages(first.id))
            DslImageStore.save(context,1,blue,library.ensureImages(second.id))
            copy=library.duplicateScript(first.id,"QA images copy")
            assertArrayEquals(red,DslImageStore.bytes(context,1,copy.id))
            DslImageStore.remove(context,1,first.id)
            assertNull(DslImageStore.bytes(context,1,first.id))
            assertArrayEquals(red,DslImageStore.bytes(context,1,copy.id))
            assertArrayEquals(blue,DslImageStore.bytes(context,1,second.id))
            assertTrue(library.deleteScript(first.id))
            assertFalse(DslImageStore.generationExists(context,first.id))
        }finally{
            library.deleteScript(first.id);library.deleteScript(second.id)
            copy?.let{library.deleteScript(it.id)}
        }
    }

    @Test fun identicalSourcesKeepSeparateActiveIdentity(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val library=WallpaperLibrary(context)
        val prefs=DpWallpaperSettings.prefs(context)
        val keys=setOf("dpWallpaperDsl",WallpaperLibrary.ACTIVE_SCRIPT,"dpWallpaperInside",GifWallpaperStore.KEY,"dpWallpaperSolid")
        val previous=prefs.all.filterKeys{it in keys}
        val first=library.saveScript(null,"QA identity A",WallpaperDsl.EXAMPLE)
        val copy=library.duplicateScript(first.id,"QA identity B")
        try{
            assertTrue(library.activate(first))
            assertEquals(first.id,library.captureActiveScript()?.id)
            assertEquals(first.id,library.imageGeneration())
            assertEquals(first.id,library.imageGeneration())
            assertTrue(library.deactivate(copy.id))
            assertEquals(first.id,library.activeScript()?.id)
            assertTrue(library.activate(copy))
            assertEquals(copy.id,library.captureActiveScript()?.id)
            assertEquals(copy.id,library.imageGeneration())
            assertTrue(library.deactivate(first.id))
            assertEquals(copy.id,library.activeScript()?.id)
            assertTrue(library.deactivate(copy.id))
            assertNull(library.activeScript())
            assertFalse(prefs.contains("dpWallpaperDsl"))
            assertEquals(DslImageStore.generation(context),library.imageGeneration())
        }finally{
            val editor=prefs.edit()
            keys.forEach{editor.remove(it)}
            previous.forEach{(key,value)->when(value){
                is String->editor.putString(key,value)
                is Boolean->editor.putBoolean(key,value)
                else->Unit
            }}
            editor.commit()
            library.deleteScript(first.id);library.deleteScript(copy.id)
        }
    }

    @Test fun namedScriptsSurviveNewInstanceAndEdit(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val library=WallpaperLibrary(context)
        val first=library.saveScript(null,"QA first",WallpaperDsl.EXAMPLE)
        val second=library.saveScript(null,"QA second",WallpaperDsl.MATRIX_DATA_EXAMPLE)
        try{
            val reopened=WallpaperLibrary(context)
            assertEquals(first,reopened.scripts().single{it.id==first.id})
            assertEquals(second,reopened.scripts().single{it.id==second.id})
            val edited=reopened.saveScript(first.id,"QA edited",WallpaperDsl.MATRIX_EXAMPLE)
            assertEquals(first.id,edited.id)
            assertEquals(edited,library.scripts().single{it.id==first.id})
            assertEquals(second,library.scripts().single{it.id==second.id})
            assertTrue(runCatching{reopened.saveScript(first.id,"QA invalid","invalid")}.isFailure)
            assertEquals(edited,library.scripts().single{it.id==first.id})
            val duplicate=reopened.duplicateScript(first.id,"QA copy")
            try{
                assertNotEquals(first.id,duplicate.id)
                assertEquals(edited.source,duplicate.source)
                assertEquals("QA copy",duplicate.name)
            }finally{library.deleteScript(duplicate.id)}
        }finally{
            library.deleteScript(first.id);library.deleteScript(second.id)
        }
    }
}
