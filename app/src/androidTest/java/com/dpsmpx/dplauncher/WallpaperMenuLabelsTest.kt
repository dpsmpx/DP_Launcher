// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.content.res.Configuration
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.*
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WallpaperMenuLabelsTest{
    private fun context(language:String):Context{
        val base=InstrumentationRegistry.getInstrumentation().targetContext
        val config=Configuration(base.resources.configuration).apply{setLocale(Locale.forLanguageTag(language))}
        return base.createConfigurationContext(config)
    }
    @Test fun allPresetsAndPalettesHaveDistinctLocalizedLabels(){
        for(lang in listOf("en","ru")){
            val c=context(lang)
            val presets=WallpaperPreset.values().map{c.getString(WallpaperMenuLabels.wallpaperPresetLabel(it))}
            val palettes=WallpaperPalette.values().map{c.getString(WallpaperMenuLabels.wallpaperPaletteLabel(it))}
            assertEquals(5,presets.toSet().size);assertEquals(4,palettes.toSet().size)
            assertTrue((presets+palettes).all{it.isNotBlank()})
            assertEquals(c.getString(R.string.wallpaper_matrix_data),presets[WallpaperPreset.MATRIX_DATA.ordinal])
        }
    }
    @Test fun optionsPreserveActionOrderAndStatusValues(){
        for(lang in listOf("en","ru")){
            val c=context(lang)
            val config=WallpaperConfig(preset=WallpaperPreset.MATRIX_DATA,palette=WallpaperPalette.FOREST,fps=20,speed=75,intensity=25,still=true)
            val labels=WallpaperMenuLabels.options(c,config,true,true)
            assertEquals(19,labels.size)
            assertEquals(c.getString(R.string.wallpaper_internal)+": "+c.getString(R.string.wallpaper_on),labels[0])
            assertEquals(c.getString(R.string.wallpaper_system_live),labels[1])
            assertEquals(c.getString(R.string.wallpaper_preview),labels[2])
            assertEquals(c.getString(R.string.wallpaper_preset)+": "+c.getString(R.string.wallpaper_matrix_data),labels[3])
            assertEquals(c.getString(R.string.wallpaper_palette)+": "+c.getString(R.string.wallpaper_forest),labels[4])
            assertEquals(c.getString(R.string.wallpaper_fps)+": 20",labels[5])
            assertEquals(c.getString(R.string.wallpaper_speed)+": 75%",labels[6])
            assertEquals(c.getString(R.string.wallpaper_intensity)+": 25%",labels[7])
            assertEquals(c.getString(R.string.wallpaper_static)+": "+c.getString(R.string.wallpaper_on),labels[8])
            assertEquals(c.getString(R.string.wallpaper_dsl)+": "+c.getString(R.string.wallpaper_on),labels[9])
            val actions=intArrayOf(R.string.wallpaper_dsl_reset,R.string.wallpaper_solid,R.string.wallpaper_gif,
                R.string.wallpaper_video,R.string.wallpaper_dsl_images,R.string.wallpaper_data_sources,
                R.string.wallpaper_dsl_help,R.string.wallpaper_library_scripts,R.string.wallpaper_library_manager)
            assertEquals(actions.map{c.getString(it)},labels.drop(10))
        }
    }
    @Test fun inactiveAndActiveStateRemainIndependent(){
        val c=context("ru")
        for(inside in listOf(true,false))for(scene in listOf(true,false))for(still in listOf(true,false)){
            val labels=WallpaperMenuLabels.options(c,WallpaperConfig(still=still),inside,scene)
            fun state(value:Boolean)=c.getString(if(value)R.string.wallpaper_on else R.string.wallpaper_off)
            assertEquals(c.getString(R.string.wallpaper_internal)+": "+state(inside),labels[0])
            assertEquals(c.getString(R.string.wallpaper_static)+": "+state(still),labels[8])
            assertEquals(c.getString(R.string.wallpaper_dsl)+": "+state(scene),labels[9])
        }
    }
}
