// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.Application

class LauncherApplication:Application(){
    override fun onCreate(){
        super.onCreate()
        runCatching{VideoConversion.clearAbandoned(this)}
        runCatching{WallpaperLibrary(this).recoverImport()}.onFailure{
            android.util.Log.w("DPLauncher","Library import recovery pending")
        }
        // All app components share this process. Recovery precedes opening any wallpaper.
        // On corrupt journal fail closed: keep files and block new archive imports, not HOME.
        runCatching{WallpaperImportJournal(this).recover()}.onFailure{
            android.util.Log.w("DPLauncher","Wallpaper import recovery pending")
        }
    }
}
