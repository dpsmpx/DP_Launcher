// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.res.Configuration
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale

@RunWith(AndroidJUnit4::class)
class WallpaperScriptChoicesTest{
    @Test fun scriptActionsKeepOriginalOrder(){
        assertEquals(listOf(R.string.wallpaper_dsl_apply,R.string.wallpaper_library_edit,
            R.string.wallpaper_library_delete,R.string.wallpaper_library_duplicate,R.string.wallpaper_preview,
            R.string.wallpaper_dsl_images),SavedScriptAction.entries.map{it.label})
    }
    @Test fun imageActionsAndRequestRangeAreStable(){
        assertEquals(listOf(R.string.wallpaper_image_import,R.string.wallpaper_image_remove),
            ScriptImageAction.entries.map{it.label})
        assertEquals(listOf(818,819,820,821),ScriptLibraryChoices.slots.map{ScriptLibraryChoices.imageRequest(it)})
        for(slot in listOf(Int.MIN_VALUE,0,5,Int.MAX_VALUE))assertNull(ScriptLibraryChoices.imageRequest(slot))
    }
    @Test fun activeLabelDoesNotChangeIdentity(){
        assertEquals("✓ Matrix",ScriptLibraryChoices.label("Matrix",true))
        assertEquals("Matrix",ScriptLibraryChoices.label("Matrix",false))
    }
    @Test fun dataSourcesKeepDistinctOriginalPreferenceKeys(){
        assertEquals(listOf(WallpaperLiveData.CLOCK,WallpaperLiveData.BATTERY,WallpaperNotificationData.KEY),
            WallpaperDataSource.entries.map{it.key})
        assertEquals(3,WallpaperDataSource.entries.map{it.key}.toSet().size)
        assertEquals(listOf(R.string.wallpaper_data_clock,R.string.wallpaper_data_battery,R.string.wallpaper_data_notifications),
            WallpaperDataSource.entries.map{it.label})
    }
    @Test fun everyActionHasLocalizedText(){
        val base=InstrumentationRegistry.getInstrumentation().targetContext
        val ids=SavedScriptAction.entries.map{it.label}+ScriptImageAction.entries.map{it.label}+WallpaperDataSource.entries.map{it.label}
        for(lang in listOf("en","ru")){
            val ctx=base.createConfigurationContext(Configuration(base.resources.configuration).apply{setLocale(Locale.forLanguageTag(lang))})
            assertTrue(ids.map{ctx.getString(it)}.all{it.isNotBlank()})
        }
    }
}
