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
