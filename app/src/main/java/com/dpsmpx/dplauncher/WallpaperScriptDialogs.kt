// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.Activity
import android.app.AlertDialog
import android.widget.*
import com.dpsmpx.dplauncher.core.WallpaperDsl
import com.dpsmpx.dplauncher.core.WallpaperScene
import com.dpsmpx.dplauncher.core.WallpaperScriptDraft

/** Presentation only: HOME owns library mutations, image generations, SAF and render policy. */
internal class WallpaperScriptDialogs(
    private val activity:Activity,
    private val locked:()->Boolean,
    private val busy:()->Boolean,
    private val dp:(Int)->Int,
    private val text:(String)->TextView,
    private val help:WallpaperDialogs
){
    fun editor(initialName:String,initialSource:String,preview:(WallpaperScene)->FrameLayout?,
               save:(WallpaperScriptDraft.Ready,Boolean)->Boolean,afterSaved:()->Unit){
        val name=EditText(activity).apply{
            setSingleLine(true);hint=activity.getString(R.string.wallpaper_library_name)
            filters=arrayOf(android.text.InputFilter.LengthFilter(120))
            setText(initialName)
        }
        val edit=EditText(activity).apply{
            inputType=android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            typeface=android.graphics.Typeface.MONOSPACE
            minLines=5;maxLines=10
            filters=arrayOf(android.text.InputFilter.LengthFilter(WallpaperDsl.MAX_CHARS))
            setText(initialSource)
        }
        val panel=LinearLayout(activity).apply{
            orientation=LinearLayout.VERTICAL
            addView(Button(activity).apply{setText(R.string.wallpaper_dsl_help);setOnClickListener{help.wallpaperDslHelp()}})
            addView(Button(activity).apply{setText(R.string.wallpaper_dsl_copy);setOnClickListener{help.copyWallpaperDslHelp()}})
            addView(name);addView(edit)
        }
        val dialog=AlertDialog.Builder(activity).setTitle(R.string.wallpaper_dsl).setView(panel)
            .setNegativeButton(android.R.string.cancel,null).setNeutralButton(R.string.wallpaper_matrix_example,null).setPositiveButton(R.string.wallpaper_preview,null).create()
        dialog.setOnShowListener{
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener{
                AlertDialog.Builder(activity).setItems(arrayOf(activity.getString(R.string.wallpaper_matrix),activity.getString(R.string.wallpaper_matrix_data))){_,index->
                    edit.setText(WallpaperScriptDraft.matrixExample(index==1))
                }.show()
            }
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{
                when(val draft=WallpaperScriptDraft.validate(name.text.toString(),edit.text.toString())){
                    WallpaperScriptDraft.BlankName->name.error=activity.getString(R.string.wallpaper_library_name)
                    is WallpaperScriptDraft.InvalidSource->edit.error=activity.getString(R.string.wallpaper_dsl_invalid)+": "+(draft.message ?: "")
                    is WallpaperScriptDraft.Ready->{
                        val frame=preview(draft.scene) ?: return@setOnClickListener
                        fun commit(apply:Boolean){
                            if(save(draft,apply)){dialog.dismiss();afterSaved()}
                        }
                        AlertDialog.Builder(activity).setTitle(R.string.wallpaper_preview).setView(frame)
                            .setNegativeButton(android.R.string.cancel,null)
                            .setNeutralButton(R.string.wallpaper_library_save){_,_->commit(false)}
                            .setPositiveButton(R.string.wallpaper_dsl_apply){_,_->commit(true)}.show()
                    }
                }
            }
        }
        dialog.show()
    }

    fun manager(summary:String,scripts:()->Unit,videos:()->Unit,preview:()->FrameLayout,export:()->Unit,importArchive:()->Unit){
        val options=arrayOf(activity.getString(R.string.wallpaper_library_scripts),activity.getString(R.string.wallpaper_library_videos),
            activity.getString(R.string.wallpaper_preview),activity.getString(R.string.wallpaper_library_export),activity.getString(R.string.wallpaper_library_import))
        val panel=LinearLayout(activity).apply{
            orientation=LinearLayout.VERTICAL
            addView(text(summary).apply{setPadding(dp(16),dp(12),dp(16),dp(8))})
        }
        val dialog=AlertDialog.Builder(activity).setTitle(R.string.wallpaper_library_manager).setView(panel)
            .setNegativeButton(android.R.string.cancel,null).create()
        options.forEachIndexed{i,label->panel.addView(Button(activity).apply{
            text=label;isAllCaps=false
            setOnClickListener{
                if(locked()||busy())return@setOnClickListener
                dialog.dismiss()
                when(i){
                    0->scripts()
                    1->videos()
                    2->AlertDialog.Builder(activity).setTitle(R.string.wallpaper_preview).setView(preview()).setPositiveButton(android.R.string.ok,null).show()
                    3->AlertDialog.Builder(activity).setMessage(R.string.wallpaper_library_export_notice).setNegativeButton(android.R.string.cancel,null)
                        .setPositiveButton(android.R.string.ok){_,_->export()}.show()
                    4->AlertDialog.Builder(activity).setMessage(R.string.wallpaper_library_import_notice).setNegativeButton(android.R.string.cancel,null)
                        .setPositiveButton(android.R.string.ok){_,_->if(!locked())importArchive()}.show()
                }
            }
        })}
        dialog.show()
    }
}
