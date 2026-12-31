// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** Pure editor input and activation policy, independent of Android UI and persistence. */
internal sealed interface WallpaperScriptDraft{
    object BlankName:WallpaperScriptDraft
    data class InvalidSource(val message:String?):WallpaperScriptDraft
    data class Ready(val title:String,val source:String,val scene:WallpaperScene):WallpaperScriptDraft

    companion object{
        fun initialSource(saved:String?,preset:WallpaperPreset):String=
            saved ?: preset.script ?: WallpaperDsl.EXAMPLE
        val examples = WallpaperPreset.entries.mapNotNull { preset ->
            val source = if (preset==WallpaperPreset.MATRIX) WallpaperDsl.MATRIX_EXAMPLE else preset.script
            source?.let { preset to it }
        }
        fun validate(name:String,source:String):WallpaperScriptDraft{
            val title=name.trim()
            if(title.isEmpty())return BlankName
            return runCatching<WallpaperScriptDraft>{Ready(title,source,WallpaperDsl.parse(source))}.getOrElse{InvalidSource(it.message)}
        }
        fun shouldActivate(apply:Boolean,wasActive:Boolean)=apply||wasActive
    }
}
