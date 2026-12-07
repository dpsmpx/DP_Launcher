// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
@RunWith(AndroidJUnit4::class)
class WallpaperRendererTest{
    @Test fun everyPresetAndPaletteRendersOpaqueFrame(){
        val bitmap=Bitmap.createBitmap(120,200,Bitmap.Config.ARGB_8888)
        try{
            val canvas=Canvas(bitmap);val renderer=DpWallpaperRenderer()
            for(preset in WallpaperPreset.values())for(palette in WallpaperPalette.values()){
                bitmap.eraseColor(0)
                renderer.draw(canvas,WallpaperConfig(preset,palette),12345L)
                assertEquals(255,android.graphics.Color.alpha(bitmap.getPixel(0,0)))
                assertEquals(255,android.graphics.Color.alpha(bitmap.getPixel(119,199)))
            }
        }finally{bitmap.recycle()}
    }
    @Test fun portableWallpaperSettingsAndBounds(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val documents=BackupDocuments(context,WorkspaceStore(context))
        val values=mapOf("dpWallpaperInside" to true,"dpWallpaperPreset" to "WAVES","dpWallpaperPalette" to "FOREST","dpWallpaperFps" to 20,"dpWallpaperSpeed" to 150,"dpWallpaperIntensity" to 75,"dpWallpaperStill" to false)
        val raw=documents.encodeSettings(Workspace(),values)
        assertEquals(values,documents.decode(raw).settings)
        assertTrue(runCatching{documents.decode(documents.encodeSettings(Workspace(),mapOf("dpWallpaperFps" to 120)))}.isFailure)
    }
}
