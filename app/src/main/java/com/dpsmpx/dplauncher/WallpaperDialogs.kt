// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.view.View
import android.widget.*
import com.dpsmpx.dplauncher.core.WallpaperScene

/** Activity-scoped wallpaper name/help/preview UI, without workspace mutations.
 * The caller still owns saved scripts, render policy and lock state.
 */
internal class WallpaperDialogs(private val activity:Activity,private val locked:()->Boolean,
    private val dp:(Int)->Int,private val message:(Int)->Unit){
    fun wallpaperLibraryName(initial:String,save:(String)->Unit){
        val input=EditText(activity).apply{setSingleLine(true);filters=arrayOf(android.text.InputFilter.LengthFilter(120));setText(initial)}
        val dialog=AlertDialog.Builder(activity).setTitle(R.string.wallpaper_library_name).setView(input)
            .setNegativeButton(android.R.string.cancel,null).setPositiveButton(android.R.string.ok,null).create()
        dialog.setOnShowListener{dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{
            if(locked())return@setOnClickListener
            val name=input.text.toString().trim()
            if(name.isEmpty()){input.error=activity.getString(R.string.wallpaper_library_name);return@setOnClickListener}
            runCatching{save(name)}.onSuccess{dialog.dismiss()}.onFailure{message(R.string.backup_failed)}
        }}
        dialog.show()
    }
    private fun wallpaperDslGuide():String=activity.assets.open("wallpaper_dsl_help.txt").bufferedReader(Charsets.UTF_8).use{it.readText()}
    fun copyWallpaperDslHelp(){
        val guide=runCatching{wallpaperDslGuide()}.getOrElse{message(R.string.wallpaper_dsl_invalid);return}
        val clipboard=activity.getSystemService(android.content.ClipboardManager::class.java)
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("DPW 1 specification",guide))
        Toast.makeText(activity,R.string.wallpaper_dsl_copied,Toast.LENGTH_SHORT).show()
    }
    fun wallpaperDslHelp(){
        val guide=runCatching{wallpaperDslGuide()}.getOrElse{message(R.string.wallpaper_dsl_invalid);return}
        val text=TextView(activity).apply{this.text=guide;setTextIsSelectable(true);setPadding(dp(16),dp(12),dp(16),dp(12))}
        val scroll=ScrollView(activity).apply{addView(text)}
        AlertDialog.Builder(activity).setTitle(R.string.wallpaper_dsl_help).setView(scroll)
            .setPositiveButton(R.string.wallpaper_dsl_copy){_,_->copyWallpaperDslHelp()}
            .setNegativeButton(android.R.string.cancel,null).show()
    }
    fun wallpaperPreview(scene:WallpaperScene?=null,scriptId:String?=null):FrameLayout{
        val video=VideoWallpaperStore.selected(activity)?.takeIf{scene!=null||DpWallpaperSettings.solid(activity)==null}
        return FrameLayout(activity).apply{
            if(video!=null){
                setBackgroundColor(Color.BLACK)
                addView(VideoWallpaperView(activity,VideoWallpaperStore.file(activity,video),true),FrameLayout.LayoutParams(-1,dp(300)))
                addView(View(activity).apply{
                    setBackgroundColor(DpWallpaperSettings.videoTint(activity))
                    importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
                },FrameLayout.LayoutParams(-1,dp(300)))
            }
            addView(DpWallpaperView(activity,scene,videoOverlay=video!=null,previewScriptId=scriptId),FrameLayout.LayoutParams(-1,dp(300)))
        }
    }
}
