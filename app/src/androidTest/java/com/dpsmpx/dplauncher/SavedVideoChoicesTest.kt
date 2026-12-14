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
class SavedVideoChoicesTest{
    @Test fun actionsKeepOriginalOrder(){
        assertEquals(listOf(R.string.wallpaper_video_apply,R.string.wallpaper_library_rename,
            R.string.wallpaper_library_reprepare,R.string.wallpaper_library_delete),SavedVideoAction.entries.map{it.label})
    }
    @Test fun sortLabelsAreExplicitAndKeepOriginalOrder(){
        assertEquals(listOf(WallpaperLibrary.Sort.RECENT,WallpaperLibrary.Sort.NAME,WallpaperLibrary.Sort.SIZE),
            WallpaperLibrary.Sort.entries)
        assertEquals(listOf(R.string.wallpaper_library_recent,R.string.wallpaper_library_name,R.string.wallpaper_library_size),
            WallpaperLibrary.Sort.entries.map(SavedVideoChoices::sortLabel))
    }
    @Test fun rowIdentityIsIndependentOfDuplicateNamesAndActiveState(){
        val first=SavedVideoRow("one","Demo","2 MB",true)
        val second=SavedVideoRow("two","Demo","2 MB",false)
        assertEquals("✓ Demo — 2 MB",first.label)
        assertEquals("Demo — 2 MB",second.label)
        assertEquals(first.id,first.copy(active=false).id)
        assertNotEquals(first.id,second.id)
        assertEquals(first.copy(active=false).label,second.label)
    }
    @Test fun localizedActionsAndSortLabelsAreNonempty(){
        val base=InstrumentationRegistry.getInstrumentation().targetContext
        val ids=SavedVideoAction.entries.map{it.label}+WallpaperLibrary.Sort.entries.map(SavedVideoChoices::sortLabel)
        for(lang in listOf("en","ru")){
            val ctx=base.createConfigurationContext(Configuration(base.resources.configuration).apply{setLocale(Locale.forLanguageTag(lang))})
            assertTrue(ids.map{ctx.getString(it)}.all{it.isNotBlank()})
        }
    }
}
