// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test
class SolidWallpaperTest{
    @Test fun exactOpaqueRgbRoundtrip(){
        for(value in SolidWallpaper.defaults+listOf("#abcdef","#012345","#FEDCBA"))
            assertEquals(value.uppercase(),SolidWallpaper.format(SolidWallpaper.parse(value)))
        assertEquals(-1,SolidWallpaper.parse("#FFFFFF"))
        assertEquals(0xff000000.toInt(),SolidWallpaper.parse("#000000"))
    }
    @Test fun rejectsAlphaAndMalformedValues(){
        for(value in listOf("","#abc","#12345678","123456","#gggggg"," #123456","#123456\n"))
            assertTrue(value,runCatching{SolidWallpaper.parse(value)}.isFailure)
    }
    @Test fun contrastAndNoAnimation(){
        assertFalse(SolidWallpaper.darkText(SolidWallpaper.parse("#000000")))
        assertTrue(SolidWallpaper.darkText(SolidWallpaper.parse("#FFFFFF")))
        assertTrue(SolidWallpaper.darkText(SolidWallpaper.parse("#808080")))
        assertFalse(WallpaperPolicy.animate(WallpaperConfig(solidColor=-1),true,true,true,false))
    }
}
