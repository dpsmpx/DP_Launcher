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
            .setNegativeButton(android.R.string.cancel,null).setNeutralButton(R.string.wallpaper_script_examples,null).setPositiveButton(R.string.wallpaper_preview,null).create()
        dialog.setOnShowListener{
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener{
                val examples=WallpaperScriptDraft.examples
                val labels=examples.map { activity.getString(WallpaperMenuLabels.wallpaperPresetLabel(it.first)) }
                AlertDialog.Builder(activity).setItems(labels.toTypedArray()){_,index->
                    edit.setText(examples[index].second)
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

    fun savedScripts(scripts:List<WallpaperLibrary.Script>,active:String?,
        thumbnail:(String)->android.graphics.Bitmap?,selected:(WallpaperLibrary.Script,SavedScriptAction)->Unit,
        manager:()->Unit,create:()->Unit){
        val adapter=WallpaperVideoThumbnails(activity,scripts.map{it.id},
            scripts.map{ScriptLibraryChoices.label(it.name,it.id==active)},thumbnail)
        val dialog=AlertDialog.Builder(activity).setTitle(R.string.wallpaper_library_scripts)
            .setAdapter(adapter){_,index->
                if(locked()||busy())return@setAdapter
                val script=scripts.getOrNull(index) ?: return@setAdapter
                val actions=SavedScriptAction.entries
                AlertDialog.Builder(activity).setTitle(script.name)
                    .setItems(actions.map{activity.getString(it.label)}.toTypedArray()){_,position->
                        if(!locked()&&!busy())actions.getOrNull(position)?.let{selected(script,it)}
                    }.setNegativeButton(android.R.string.cancel,null).show()
            }.setNegativeButton(android.R.string.cancel,null)
            .setNeutralButton(R.string.wallpaper_library_manager){_,_->manager()}
            .setPositiveButton(R.string.wallpaper_library_new){_,_->if(!locked()&&!busy())create()}.create()
        dialog.setOnDismissListener{adapter.close()}
        dialog.show()
    }
    fun savedPreview(name:String,frame:FrameLayout,apply:()->Unit){
        AlertDialog.Builder(activity).setTitle(name).setView(frame)
            .setNegativeButton(android.R.string.cancel,null)
            .setPositiveButton(R.string.wallpaper_dsl_apply){_,_->if(!locked()&&!busy())apply()}.show()
    }
    fun confirmDelete(name:String,delete:()->Unit){
        AlertDialog.Builder(activity).setTitle(R.string.wallpaper_library_delete).setMessage(name)
            .setNegativeButton(android.R.string.cancel,null)
            .setPositiveButton(android.R.string.ok){_,_->if(!locked()&&!busy())delete()}.show()
    }
    fun images(title:String,present:(Int)->Boolean,selected:(Int,ScriptImageAction)->Unit){
        val slots=ScriptLibraryChoices.slots.toList()
        val labels=slots.map{slot->activity.getString(R.string.wallpaper_image_slot,slot)+": "+
            activity.getString(if(present(slot))R.string.wallpaper_on else R.string.wallpaper_off)}
        AlertDialog.Builder(activity).setTitle(title).setItems(labels.toTypedArray()){_,index->
            val slot=slots.getOrNull(index) ?: return@setItems
            val actions=ScriptImageAction.entries
            AlertDialog.Builder(activity).setTitle(activity.getString(R.string.wallpaper_image_slot,slot))
                .setItems(actions.map{activity.getString(it.label)}.toTypedArray()){_,position->
                    actions.getOrNull(position)?.let{selected(slot,it)}
                }.setNegativeButton(android.R.string.cancel,null).show()
        }.setNegativeButton(android.R.string.cancel,null).show()
    }
    fun dataSources(enabled:(WallpaperDataSource)->Boolean,save:(Map<WallpaperDataSource,Boolean>)->Unit){
        val sources=WallpaperDataSource.entries
        val checked=BooleanArray(sources.size){enabled(sources[it])}
        AlertDialog.Builder(activity).setTitle(R.string.wallpaper_data_sources)
            .setMultiChoiceItems(sources.map{activity.getString(it.label)}.toTypedArray(),checked){_,i,on->
                if(i in checked.indices)checked[i]=on
            }.setNegativeButton(android.R.string.cancel,null)
            .setPositiveButton(android.R.string.ok){_,_->if(!locked())save(sources.associateWith{checked[it.ordinal]})}.show()
    }
    fun notificationNotice(openSettings:()->Unit){
        AlertDialog.Builder(activity).setTitle(R.string.wallpaper_data_notifications)
            .setMessage(R.string.wallpaper_data_notice)
            .setNegativeButton(android.R.string.cancel,null)
            .setPositiveButton(android.R.string.ok){_,_->openSettings()}.show()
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
