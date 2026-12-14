// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.widget.FrameLayout
import com.dpsmpx.dplauncher.core.SolidWallpaper
import com.dpsmpx.dplauncher.core.WallpaperConfig
import com.dpsmpx.dplauncher.core.WallpaperPreset
import com.dpsmpx.dplauncher.core.WallpaperPalette

/** Activity-scoped settings presentation, without preference writes or workspace access. */
internal class WallpaperSettingsDialogs(private val activity:Activity){
    private fun <T> menu(title:String,choices:List<T>,label:(T)->String,selected:(T)->Unit){
        AlertDialog.Builder(activity).setTitle(title).setItems(choices.map(label).toTypedArray()){_,index->
            choices.getOrNull(index)?.let(selected)
        }.setNegativeButton(android.R.string.cancel,null).show()
    }
    private fun <T> choose(values:List<T>,current:T,label:(T)->String,selected:(T)->Unit){
        AlertDialog.Builder(activity).setSingleChoiceItems(values.map(label).toTypedArray(),values.indexOf(current)){dialog,index->
            dialog.dismiss()
            values.getOrNull(index)?.let(selected)
        }.show()
    }
    fun procedural(config:WallpaperConfig,inside:Boolean,scene:Boolean,selected:(WallpaperAction)->Unit){
        menu(activity.getString(R.string.wallpaper_dp),WallpaperAction.entries,
            {WallpaperMenuLabels.label(activity,it,config,inside,scene)},selected)
    }
    fun preset(current:WallpaperPreset,selected:(WallpaperPreset)->Unit){
        choose(WallpaperPreset.entries,current,{activity.getString(WallpaperMenuLabels.wallpaperPresetLabel(it))},selected)
    }
    fun palette(current:WallpaperPalette,selected:(WallpaperPalette)->Unit){
        choose(WallpaperPalette.entries,current,{activity.getString(WallpaperMenuLabels.wallpaperPaletteLabel(it))},selected)
    }
    fun number(setting:WallpaperNumberSetting,config:WallpaperConfig,selected:(Int)->Unit){
        choose(setting.values,setting.current(config),{it.toString()},selected)
    }
    fun solid(current:Int?,selected:(SolidWallpaperAction)->Unit){
        val title=activity.getString(R.string.wallpaper_solid)+(current?.let{": "+SolidWallpaper.format(it)} ?: "")
        menu(title,SolidWallpaperAction.entries,{activity.getString(it.label)},selected)
    }
    fun solidColor(current:Int?,custom:Boolean,apply:(Int)->Unit){
        SolidWallpaperPicker.show(activity,current ?: Color.BLACK,custom,apply)
    }
    fun video(selected:(VideoWallpaperAction)->Unit){
        menu(activity.getString(R.string.wallpaper_video),VideoWallpaperAction.entries,{activity.getString(it.label)},selected)
    }
    fun gif(selected:(GifWallpaperAction)->Unit){
        menu(activity.getString(R.string.wallpaper_gif),GifWallpaperAction.entries,{activity.getString(it.label)},selected)
    }
    fun preview(frame:FrameLayout){
        AlertDialog.Builder(activity).setTitle(R.string.wallpaper_preview).setView(frame)
            .setPositiveButton(android.R.string.ok,null).show()
    }
}
