// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import com.dpsmpx.dplauncher.core.*

internal object DpWallpaperSettings{
    fun prefs(context:Context)=context.getSharedPreferences("ui",Context.MODE_PRIVATE)
    fun read(context:Context):WallpaperConfig{
        val p=prefs(context)
        return runCatching{
            WallpaperConfig(
                runCatching{WallpaperPreset.valueOf(p.getString("dpWallpaperPreset","AURORA").orEmpty())}.getOrDefault(WallpaperPreset.AURORA),
                runCatching{WallpaperPalette.valueOf(p.getString("dpWallpaperPalette","OCEAN").orEmpty())}.getOrDefault(WallpaperPalette.OCEAN),
                p.getInt("dpWallpaperFps",15),p.getInt("dpWallpaperSpeed",100),p.getInt("dpWallpaperIntensity",50),p.getBoolean("dpWallpaperStill",false),solid(context)
            ).bounded()
        }.getOrDefault(WallpaperConfig())
    }
    fun solid(context:Context):Int?=runCatching{prefs(context).getString("dpWallpaperSolid",null)?.let(SolidWallpaper::parse)}.getOrNull()
    private val matrixData by lazy{WallpaperDsl.parse(WallpaperDsl.MATRIX_DATA_EXAMPLE)}
    fun scene(context:Context):WallpaperScene?=runCatching{
        prefs(context).getString("dpWallpaperDsl",null)?.let(WallpaperDsl::parse)
            ?: if(read(context).preset==WallpaperPreset.MATRIX_DATA)matrixData else null
    }.getOrNull()
    fun videoTint(context:Context):Int{
        val p=prefs(context)
        val rgb=when(p.getString("workspaceTint","SLATE")){
            "BLACK"->0x000000;"BLUE"->0x142C48;"GREEN"->0x15382C;else->0x202A34
        }
        return WallpaperPolicy.tintColor(rgb,p.getInt("dpWallpaperVideoTint",0))
    }
    fun relevant(key:String?)=key==null||key.startsWith("dpWallpaper")
}
