// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.SharedPreferences

/** Keep the old selection and every affected preference if activation fails.
 * The caller may remove the candidate only after a confirmed rollback.
 */
internal object VideoSelection{
    enum class Result{APPLIED,ROLLED_BACK,UNCERTAIN}
    private val keys=setOf(VideoWallpaperStore.KEY,GifWallpaperStore.KEY,"dpWallpaperSolid","dpWallpaperInside")
    fun apply(prefs:SharedPreferences,id:String,commit:(SharedPreferences.Editor)->Boolean={it.commit()}):Result{
        require(id.matches(Regex("[0-9a-f]{32}")))
        val before=prefs.all.filterKeys{it in keys}
        val editor=prefs.edit().putString(VideoWallpaperStore.KEY,id)
            .remove(GifWallpaperStore.KEY).remove("dpWallpaperSolid").putBoolean("dpWallpaperInside",true)
        if(runCatching{commit(editor)}.getOrDefault(false))return Result.APPLIED
        val rollback=prefs.edit()
        for(key in keys){
            when(val value=before[key]){
                is String->rollback.putString(key,value)
                is Boolean->rollback.putBoolean(key,value)
                null->rollback.remove(key)
                else->return Result.UNCERTAIN
            }
        }
        val restored=runCatching{commit(rollback)}.getOrDefault(false)
        return if(restored&&prefs.all.filterKeys{it in keys}==before)Result.ROLLED_BACK else Result.UNCERTAIN
    }
}
