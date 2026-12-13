// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import com.dpsmpx.dplauncher.core.WallpaperConfig
import com.dpsmpx.dplauncher.core.WallpaperPreset
import com.dpsmpx.dplauncher.core.WallpaperPalette

/** Localized menu presentation; no preference writes or workspace access. */
internal object WallpaperMenuLabels{
    fun options(context:Context,config:WallpaperConfig,inside:Boolean,hasScene:Boolean):Array<String>{
        return arrayOf(
            context.getString(R.string.wallpaper_internal)+": "+context.getString(if(inside)R.string.wallpaper_on else R.string.wallpaper_off),
            context.getString(R.string.wallpaper_system_live),
            context.getString(R.string.wallpaper_preview),
            context.getString(R.string.wallpaper_preset)+": "+context.getString(wallpaperPresetLabel(config.preset)),
            context.getString(R.string.wallpaper_palette)+": "+context.getString(wallpaperPaletteLabel(config.palette)),
            context.getString(R.string.wallpaper_fps)+": "+config.fps,
            context.getString(R.string.wallpaper_speed)+": "+config.speed+"%",
            context.getString(R.string.wallpaper_intensity)+": "+config.intensity+"%",
            context.getString(R.string.wallpaper_static)+": "+context.getString(if(config.still)R.string.wallpaper_on else R.string.wallpaper_off),
            context.getString(R.string.wallpaper_dsl)+": "+context.getString(if(hasScene)R.string.wallpaper_on else R.string.wallpaper_off),
            context.getString(R.string.wallpaper_dsl_reset),
            context.getString(R.string.wallpaper_solid),
            context.getString(R.string.wallpaper_gif),
            context.getString(R.string.wallpaper_video),
            context.getString(R.string.wallpaper_dsl_images),
            context.getString(R.string.wallpaper_data_sources),
            context.getString(R.string.wallpaper_dsl_help),
            context.getString(R.string.wallpaper_library_scripts),
            context.getString(R.string.wallpaper_library_manager)
        )
    }
    fun wallpaperPresetLabel(preset:WallpaperPreset)=when(preset){
        WallpaperPreset.MATRIX->R.string.wallpaper_matrix
        WallpaperPreset.MATRIX_DATA->R.string.wallpaper_matrix_data
        WallpaperPreset.AURORA->R.string.wallpaper_aurora
        WallpaperPreset.ORBITS->R.string.wallpaper_orbits
        WallpaperPreset.WAVES->R.string.wallpaper_waves
    }
    fun wallpaperPaletteLabel(palette:WallpaperPalette)=when(palette){
        WallpaperPalette.OCEAN->R.string.wallpaper_ocean
        WallpaperPalette.FOREST->R.string.wallpaper_forest
        WallpaperPalette.DUSK->R.string.wallpaper_dusk
        WallpaperPalette.MONO->R.string.wallpaper_mono
    }
}
