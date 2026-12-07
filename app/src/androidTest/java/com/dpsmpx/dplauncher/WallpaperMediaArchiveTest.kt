// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.util.zip.ZipOutputStream
import java.util.zip.ZipEntry

@RunWith(AndroidJUnit4::class)
class WallpaperMediaArchiveTest{
    private fun zip(vararg entries:Pair<String,ByteArray>):ByteArray{
        val output=ByteArrayOutputStream()
        ZipOutputStream(output).use{z->for((name,data) in entries){z.putNextEntry(ZipEntry(name));z.write(data);z.closeEntry()}}
        return output.toByteArray()
    }
    private fun manifest(settings:String)=("""{"type":"dp-wallpaper-media","schema":1,"settings":"""+settings+"}").toByteArray()
    @Test fun stageAndDiscardDoNotChangeActiveSlots(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val archive=WallpaperMediaArchive(context)
        val bitmap=Bitmap.createBitmap(8,8,Bitmap.Config.ARGB_8888)
        val png=ByteArrayOutputStream()
        try{bitmap.eraseColor(Color.RED);assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,png))}finally{bitmap.recycle()}
        val old=DslImageStore.generation(context)
        val source=zip("manifest.json" to manifest("""{"dpWallpaperFps":15}"""),"image2" to png.toByteArray())
        val staged=archive.read(source.inputStream())
        try{
            assertEquals(1,staged.slots);assertEquals(15,staged.settings["dpWallpaperFps"])
            assertEquals(old,DslImageStore.generation(context))
            assertArrayEquals(png.toByteArray(),DslImageStore.bytes(context,2,staged.generation))
        }finally{archive.discard(staged)}
        assertFalse(DslImageStore.file(context,2,staged.generation).baseFile.exists())
    }
    @Test fun recoveryDiscardsUncommittedCandidateAndKeepsActiveGeneration(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val archive=WallpaperMediaArchive(context)
        val journal=WallpaperImportJournal(context)
        val old=DslImageStore.generation(context)
        val bitmap=Bitmap.createBitmap(8,8,Bitmap.Config.ARGB_8888)
        val png=ByteArrayOutputStream()
        try{bitmap.eraseColor(Color.RED);assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,png))}finally{bitmap.recycle()}
        val staged=archive.read(zip("manifest.json" to manifest("{}"),"image2" to png.toByteArray()).inputStream())
        try{
            assertEquals(staged.generation,journal.pending()?.candidate)
            assertTrue(DslImageStore.generationExists(context,staged.generation))
            assertTrue(journal.recover())
            assertFalse(DslImageStore.generationExists(context,staged.generation))
            assertEquals(old,DslImageStore.generation(context))
            assertFalse(journal.recover())
        }finally{archive.discard(staged)}
    }
    @Test fun recoveryKeepsCommittedCandidateAndDeletesOnlyJournaledOldFiles(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val prefs=DpWallpaperSettings.prefs(context)
        val previous=prefs.getString(DslImageStore.GENERATION,null)
        val journal=WallpaperImportJournal(context)
        val old=DslImageStore.newGeneration();val candidate=DslImageStore.newGeneration();val unrelated=DslImageStore.newGeneration()
        val bitmap=Bitmap.createBitmap(8,8,Bitmap.Config.ARGB_8888)
        val png=ByteArrayOutputStream()
        try{bitmap.eraseColor(Color.GREEN);assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,png))}finally{bitmap.recycle()}
        try{
            DslImageStore.save(context,1,png.toByteArray(),old)
            DslImageStore.save(context,1,png.toByteArray(),unrelated)
            assertTrue(prefs.edit().putString(DslImageStore.GENERATION,old).commit())
            journal.begin(candidate)
            DslImageStore.save(context,1,png.toByteArray(),candidate)
            journal.prepareCommit(candidate,WallpaperImportJournal.Previous(old,null,null))
            // Simulate process death after the preference commit but before cleanup.
            assertTrue(prefs.edit().putString(DslImageStore.GENERATION,candidate).commit())
            assertTrue(journal.recover())
            assertTrue(DslImageStore.generationExists(context,candidate))
            assertFalse(DslImageStore.generationExists(context,old))
            assertTrue(DslImageStore.generationExists(context,unrelated))
            assertNull(journal.pending())
        }finally{
            journal.recover()
            assertTrue(prefs.edit().putString(DslImageStore.GENERATION,previous).commit())
            for(id in listOf(old,candidate,unrelated))DslImageStore.deleteGeneration(context,id)
        }
    }
    @Test fun rejectsPathsBadSettingsAndMissingManifest(){
        val archive=WallpaperMediaArchive(InstrumentationRegistry.getInstrumentation().targetContext)
        for(bytes in listOf(
            zip("../manifest.json" to manifest("{}")),
            zip("manifest.json" to manifest("""{"dpWallpaperFps":120}""")),
            zip("manifest.json" to manifest("""{"uiTheme":"LIGHT"}""")),
            zip("image1" to ByteArray(16)),
            zip("manifest.json" to manifest("{}"),"unexpected" to byteArrayOf(1))
        ))assertTrue(runCatching{archive.read(bytes.inputStream())}.isFailure)
    }
}
