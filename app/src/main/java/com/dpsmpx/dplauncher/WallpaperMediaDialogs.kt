// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.Activity
import android.app.AlertDialog
import android.app.WallpaperManager
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.os.SystemClock
import android.view.View
import android.widget.FrameLayout
import com.dpsmpx.dplauncher.core.WallpaperPolicy

/** Activity-scoped media presentation. Caller owns conversion, GIF persistence and HOME rendering. */
internal class WallpaperMediaDialogs(private val activity:Activity,private val prefs:SharedPreferences,
    private val locked:()->Boolean,private val dp:(Int)->Int,private val message:(Int)->Unit,
    private val changed:()->Unit){
    fun savedVideos(rows:List<SavedVideoRow>,summary:String,available:()->Boolean,
        selected:(SavedVideoRow,SavedVideoAction)->Unit,sort:()->Unit,choose:()->Unit){
        val thumbnails=WallpaperVideoThumbnails(activity,rows.map{it.id},rows.map{it.label})
        val dialog=AlertDialog.Builder(activity)
            .setTitle(activity.getString(R.string.wallpaper_library_videos)+" · "+summary)
            .setAdapter(thumbnails){_,index->
                if(!available())return@setAdapter
                val row=rows.getOrNull(index) ?: return@setAdapter
                val actions=SavedVideoAction.entries
                AlertDialog.Builder(activity).setTitle(row.name)
                    .setItems(actions.map{activity.getString(it.label)}.toTypedArray()){_,position->
                        if(available())actions.getOrNull(position)?.let{selected(row,it)}
                    }.setNegativeButton(android.R.string.cancel,null).show()
            }.setNegativeButton(android.R.string.cancel,null)
            .setNeutralButton(R.string.wallpaper_library_sort){_,_->if(available())sort()}
            .setPositiveButton(R.string.wallpaper_video_choose){_,_->if(available())choose()}.create()
        dialog.setOnDismissListener{thumbnails.close()}
        dialog.show()
    }
    fun videoSort(current:WallpaperLibrary.Sort,available:()->Boolean,selected:(WallpaperLibrary.Sort)->Unit){
        val modes=WallpaperLibrary.Sort.entries
        AlertDialog.Builder(activity).setTitle(R.string.wallpaper_library_sort)
            .setSingleChoiceItems(modes.map{activity.getString(SavedVideoChoices.sortLabel(it))}.toTypedArray(),modes.indexOf(current)){dialog,index->
                if(!available())return@setSingleChoiceItems
                val mode=modes.getOrNull(index) ?: return@setSingleChoiceItems
                dialog.dismiss();selected(mode)
            }.setNegativeButton(android.R.string.cancel,null).show()
    }
    fun confirmVideoDelete(name:String,available:()->Boolean,delete:()->Unit){
        AlertDialog.Builder(activity).setTitle(R.string.wallpaper_library_delete).setMessage(name)
            .setNegativeButton(android.R.string.cancel,null)
            .setPositiveButton(android.R.string.ok){_,_->if(available())delete()}.show()
    }
    fun chooseVideoTint(){
        val values=intArrayOf(0,10,20,30,50,70,100)
        AlertDialog.Builder(activity).setTitle(R.string.wallpaper_video_tint)
            .setSingleChoiceItems(values.map{"$it%"}.toTypedArray(),values.indexOf(prefs.getInt("dpWallpaperVideoTint",0))){dialog,i->
                if(!locked()){prefs.edit().putInt("dpWallpaperVideoTint",values[i]).apply();changed()}
                dialog.dismiss()
            }.setNegativeButton(android.R.string.cancel,null).show()
    }
    fun systemVideoWallpaper(){
        val id=VideoWallpaperStore.selected(activity)
        if(id==null||!VideoWallpaperStore.file(activity,id).isFile){
            message(R.string.wallpaper_video_choose);return
        }
        AlertDialog.Builder(activity).setTitle(R.string.wallpaper_video_system)
            .setMessage(R.string.wallpaper_video_system_notice)
            .setNegativeButton(android.R.string.cancel,null).setPositiveButton(android.R.string.ok){_,_->
                if(locked()){message(R.string.backup_locked);return@setPositiveButton}
                val intent=Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
                    .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,android.content.ComponentName(activity,DpVideoWallpaperService::class.java))
                runCatching{activity.startActivity(intent)}.onFailure{message(R.string.wallpaper_unavailable)}
            }.show()
    }
    fun previewConvertedVideo(id:String){
        var playable=false
        val dialog=AlertDialog.Builder(activity).setTitle(R.string.wallpaper_video_preview)
            .setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.wallpaper_video_apply,null).create()
        val preview=VideoWallpaperView(activity,VideoWallpaperStore.file(activity,id),true){ok->
            playable=ok
            if(dialog.isShowing)dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.isEnabled=ok
        }
        val box=FrameLayout(activity).apply{
            setBackgroundColor(Color.BLACK)
            addView(preview,FrameLayout.LayoutParams(-1,dp(300)))
            addView(View(activity).apply{
                setBackgroundColor(DpWallpaperSettings.videoTint(activity))
                importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
            },FrameLayout.LayoutParams(-1,dp(300)))
            addView(DpWallpaperView(activity,videoOverlay=true),FrameLayout.LayoutParams(-1,dp(300)))
        }
        dialog.setView(box)
         dialog.setOnShowListener{
            val button=dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            button.isEnabled=playable
            button.setOnClickListener{
                if(locked()){message(R.string.backup_locked);return@setOnClickListener}
                if(!playable)return@setOnClickListener
                // A failed archive activation may still own both old and candidate files.
                val pending=runCatching{WallpaperImportJournal(activity).pending()!=null}.getOrDefault(true)
                if(pending){
                    message(R.string.backup_failed)
                    return@setOnClickListener
                }
                val oldGif=GifWallpaperStore.selected(activity)
                when(VideoSelection.apply(prefs,id)){
                    VideoSelection.Result.APPLIED->{
                        dialog.dismiss()
                        oldGif?.let{GifWallpaperStore.delete(activity,it)}
                        changed()
                    }
                    VideoSelection.Result.ROLLED_BACK->{
                        // Both prepared videos remain in the library.
                        message(R.string.wallpaper_video_invalid);dialog.dismiss()
                    }
                    VideoSelection.Result.UNCERTAIN->{
                        // Keep both media files until the persistent selection can be inspected.
                        message(R.string.wallpaper_video_invalid);dialog.dismiss()
                    }
                }
            }
        }
        dialog.show()
    }
    fun previewGif(frame:GifFrame,apply:()->Unit){
        val preview=object:View(activity){
            override fun onDraw(canvas:android.graphics.Canvas){
                super.onDraw(canvas)
                val config=DpWallpaperSettings.read(activity).copy(solidColor=null)
                val power=activity.getSystemService(android.os.PowerManager::class.java)
                val animate=frame.animated&&WallpaperPolicy.animate(config,isShown&&windowVisibility==VISIBLE,isAttachedToWindow,power.isInteractive,power.isPowerSaveMode)
                frame.draw(canvas,config,if(animate)SystemClock.elapsedRealtime() else 0L)
                if(animate)postInvalidateDelayed(WallpaperPolicy.frameDelay(config))
            }
        }
        val box=FrameLayout(activity).apply{addView(preview,FrameLayout.LayoutParams(-1,dp(300)))}
        AlertDialog.Builder(activity).setTitle(R.string.wallpaper_preview).setView(box)
            .setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.wallpaper_dsl_apply){_,_->
                if(locked()){message(R.string.backup_locked)}
                else apply()
            }.show()
    }
}
