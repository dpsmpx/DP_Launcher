// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import com.dpsmpx.dplauncher.core.WallpaperConfig
import com.dpsmpx.dplauncher.core.WallpaperPreset
import com.dpsmpx.dplauncher.core.WallpaperPalette

/** Localized menu presentation; no preference writes or workspace access. */
internal object WallpaperMenuLabels{
    fun options(context:Context,config:WallpaperConfig,inside:Boolean,hasScene:Boolean):Array<String> =
        WallpaperAction.entries.map{label(context,it,config,inside,hasScene)}.toTypedArray()
    fun label(context:Context,action:WallpaperAction,config:WallpaperConfig,inside:Boolean,hasScene:Boolean):String{
        fun state(on:Boolean)=context.getString(if(on)R.string.wallpaper_on else R.string.wallpaper_off)
        val suffix=when(action){
            WallpaperAction.INTERNAL->state(inside)
            WallpaperAction.PRESET->context.getString(wallpaperPresetLabel(config.preset))
            WallpaperAction.PALETTE->context.getString(wallpaperPaletteLabel(config.palette))
            WallpaperAction.FPS->config.fps.toString()
            WallpaperAction.SPEED->"${config.speed}%"
            WallpaperAction.INTENSITY->"${config.intensity}%"
            WallpaperAction.STATIC->state(config.still)
            WallpaperAction.DSL->state(hasScene)
            else->null
        }
        return context.getString(action.label)+(suffix?.let{": "+it} ?: "")
    }
    fun wallpaperPresetLabel(preset:WallpaperPreset)=when(preset){
        WallpaperPreset.MATRIX->R.string.wallpaper_matrix
        WallpaperPreset.MATRIX_DATA->R.string.wallpaper_matrix_data
        WallpaperPreset.ISOLINES->R.string.wallpaper_isolines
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
