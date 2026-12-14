// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.Activity
import android.app.AlertDialog
import android.graphics.drawable.Drawable
import android.widget.EditText
import android.widget.ImageView

/** Presentation only; HOME owns worker tasks, resource loading, persistence and cache invalidation. */
internal class IconSettingsDialogs(private val activity:Activity,private val dp:(Int)->Int,private val message:(Int)->Unit){
    fun apps(labels:List<String>,selected:(Int)->Unit){
        AlertDialog.Builder(activity).setTitle(R.string.individual_icons)
            .setItems(labels.toTypedArray()){_,index->selected(index)}
            .setNegativeButton(android.R.string.cancel,null).show()
    }
    fun mode(label:String,current:IconChoiceMode,selected:(IconChoiceMode)->Unit){
        val modes=IconChoiceMode.values()
        val labels=arrayOf(activity.getString(R.string.icon_inherit),activity.getString(R.string.icon_pack_system),activity.getString(R.string.icon_choose_drawable))
        AlertDialog.Builder(activity).setTitle(activity.getString(R.string.individual_icon)+" · "+label)
            .setSingleChoiceItems(labels,current.ordinal){dialog,index->dialog.dismiss();selected(modes[index])}
            .setNegativeButton(android.R.string.cancel,null).show()
    }
    fun appPack(packs:List<Pair<String,String>>,selected:(String)->Unit){
        AlertDialog.Builder(activity).setTitle(R.string.icon_pack)
            .setItems(packs.map(IconPackChoices::label).toTypedArray()){_,index->selected(packs[index].first)}
            .setNegativeButton(android.R.string.cancel,null).show()
    }
    fun query(initial:String,selected:(String)->Unit){
        val field=EditText(activity).apply{hint=activity.getString(R.string.icon_drawable_search);setSingleLine(true);setText(initial)}
        AlertDialog.Builder(activity).setTitle(R.string.icon_drawable_search).setView(field)
            .setPositiveButton(android.R.string.ok){_,_->selected(field.text.toString().take(128))}
            .setNegativeButton(android.R.string.cancel,null).show()
    }
    fun matches(names:List<String>,searchAgain:()->Unit,selected:(String)->Unit){
        AlertDialog.Builder(activity).setTitle(R.string.icon_choose_drawable)
            .setItems(names.toTypedArray()){_,index->selected(names[index])}
            .setNeutralButton(R.string.icon_drawable_search){_,_->searchAgain()}
            .setNegativeButton(android.R.string.cancel,null).show()
    }
    fun preview(name:String,drawable:Drawable,selected:()->Unit){
        val view=ImageView(activity).apply{
            setImageDrawable(drawable);scaleType=ImageView.ScaleType.FIT_CENTER;minimumHeight=dp(96)
            setPadding(dp(16),dp(16),dp(16),dp(16))
        }
        AlertDialog.Builder(activity).setTitle(name).setView(view)
            .setPositiveButton(android.R.string.ok){_,_->selected()}
            .setNegativeButton(android.R.string.cancel,null).show()
    }
    fun globalPack(packs:List<Pair<String,String>>,current:String,selected:(String)->Unit){
        val choices=IconPackChoices.global(packs,activity.getString(R.string.icon_pack_system),current)
        AlertDialog.Builder(activity).setTitle(if(choices.missing)R.string.icon_pack_missing else R.string.icon_pack)
            .setSingleChoiceItems(choices.names.toTypedArray(),choices.selectedIndex){dialog,index->
                selected(choices.ids[index]);dialog.dismiss()
            }.setNegativeButton(android.R.string.cancel,null).show()
    }
    fun dock(ids:List<String>,labels:List<String>,existing:List<String>,selected:(List<String>)->Unit){
        require(ids.size==labels.size)
        val draft=DockSelection(ids,existing)
        val dialog=AlertDialog.Builder(activity).setTitle(R.string.dock_select)
            .setMultiChoiceItems(labels.toTypedArray(),draft.checks()){d,index,checked->
                if(!draft.set(index,checked)){
                    (d as AlertDialog).listView.setItemChecked(index,false);message(R.string.dock_limit)
                }
            }.setPositiveButton(android.R.string.ok){_,_->selected(draft.wanted())}
            .setNegativeButton(android.R.string.cancel,null).create()
        dialog.show()
    }
}
