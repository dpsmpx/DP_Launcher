// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import com.dpsmpx.dplauncher.core.WallpaperConfig

/** A single ordered source for labels and action dispatch. */
internal enum class WallpaperAction(val label:Int){
    INTERNAL(R.string.wallpaper_internal), SYSTEM_LIVE(R.string.wallpaper_system_live),
    PREVIEW(R.string.wallpaper_preview), PRESET(R.string.wallpaper_preset),
    PALETTE(R.string.wallpaper_palette), FPS(R.string.wallpaper_fps),
    SPEED(R.string.wallpaper_speed), INTENSITY(R.string.wallpaper_intensity),
    STATIC(R.string.wallpaper_static), DSL(R.string.wallpaper_dsl),
    RESET_DSL(R.string.wallpaper_dsl_reset), SOLID(R.string.wallpaper_solid),
    GIF(R.string.wallpaper_gif), VIDEO(R.string.wallpaper_video),
    IMAGES(R.string.wallpaper_dsl_images), DATA(R.string.wallpaper_data_sources),
    HELP(R.string.wallpaper_dsl_help), SCRIPTS(R.string.wallpaper_library_scripts),
    LIBRARY(R.string.wallpaper_library_manager)
}
internal enum class SolidWallpaperAction(val label:Int){
    STANDARD(R.string.wallpaper_standard_colors), CUSTOM(R.string.wallpaper_custom_color),
    RESET(R.string.wallpaper_solid_reset)
}
internal enum class VideoWallpaperAction(val label:Int){
    CHOOSE(R.string.wallpaper_video_choose), SYSTEM(R.string.wallpaper_video_system),
    DISABLE(R.string.wallpaper_library_disable), TINT(R.string.wallpaper_video_tint),
    LIBRARY(R.string.wallpaper_library_videos)
}
internal enum class GifWallpaperAction(val label:Int){
    CHOOSE(R.string.wallpaper_gif_choose), REMOVE(R.string.wallpaper_gif_remove)
}
internal enum class WallpaperNumberSetting(val key:String,val values:List<Int>){
    FPS("dpWallpaperFps",listOf(5,10,15,20,30)),
    SPEED("dpWallpaperSpeed",listOf(0,25,50,100,150,200)),
    INTENSITY("dpWallpaperIntensity",listOf(0,25,50,75,100));
    fun current(config:WallpaperConfig)=when(this){
        FPS->config.fps
        SPEED->config.speed
        INTENSITY->config.intensity
    }
}
