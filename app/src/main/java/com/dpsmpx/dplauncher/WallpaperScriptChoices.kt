// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

/** Stable presentation order; callers receive typed actions, not row indices. */
internal enum class SavedScriptAction(val label:Int){
    APPLY(R.string.wallpaper_dsl_apply), EDIT(R.string.wallpaper_library_edit),
    DELETE(R.string.wallpaper_library_delete), DUPLICATE(R.string.wallpaper_library_duplicate),
    PREVIEW(R.string.wallpaper_preview), IMAGES(R.string.wallpaper_dsl_images)
}
internal enum class ScriptImageAction(val label:Int){
    IMPORT(R.string.wallpaper_image_import), REMOVE(R.string.wallpaper_image_remove)
}
internal enum class WallpaperDataSource(val key:String,val label:Int){
    CLOCK(WallpaperLiveData.CLOCK,R.string.wallpaper_data_clock),
    BATTERY(WallpaperLiveData.BATTERY,R.string.wallpaper_data_battery),
    NOTIFICATIONS(WallpaperNotificationData.KEY,R.string.wallpaper_data_notifications)
}
internal object ScriptLibraryChoices{
    val slots=1..4
    fun imageRequest(slot:Int):Int?=if(slot in slots)817+slot else null
    fun label(name:String,active:Boolean)=if(active)"✓ "+name else name
}
