// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

internal enum class SavedVideoAction(val label:Int){
    APPLY(R.string.wallpaper_video_apply),
    RENAME(R.string.wallpaper_library_rename),
    REPREPARE(R.string.wallpaper_library_reprepare),
    DELETE(R.string.wallpaper_library_delete)
}
internal object SavedVideoChoices{
    fun sortLabel(sort:WallpaperLibrary.Sort)=when(sort){
        WallpaperLibrary.Sort.RECENT->R.string.wallpaper_library_recent
        WallpaperLibrary.Sort.NAME->R.string.wallpaper_library_name
        WallpaperLibrary.Sort.SIZE->R.string.wallpaper_library_size
    }
    fun rowLabel(name:String,size:String,active:Boolean)=ScriptLibraryChoices.label(name,active)+" — "+size
}
internal data class SavedVideoRow(val id:String,val name:String,val size:String,val active:Boolean){
    val label:String get()=SavedVideoChoices.rowLabel(name,size,active)
}
