// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.Activity
import android.app.AlertDialog
import android.widget.*
import com.dpsmpx.dplauncher.core.FolderAccess
import com.dpsmpx.dplauncher.core.FolderSymbols
import java.util.Locale

/** Activity-scoped presentation. HOME retains workspace mutation, lock checks, capacity and rendering. */
internal class WorkspaceDialogs(private val activity:Activity,private val text:(String)->TextView){
    fun name(initial:String,action:(String)->Unit){
        val edit=EditText(activity).apply{setText(initial)}
        AlertDialog.Builder(activity).setTitle(R.string.folder_name).setView(edit)
            .setPositiveButton(android.R.string.ok){_,_->action(edit.text.toString())}
            .setNegativeButton(android.R.string.cancel,null).show()
    }

    fun emptyMenu(root:Boolean,locked:Boolean,canExtract:Boolean,selected:(WorkspaceMenuAction)->Unit){
        val actions=WorkspaceMenuAction.available(root,locked,canExtract)
        AlertDialog.Builder(activity).setItems(actions.map{activity.getString(it.label)}.toTypedArray()){_,index->
            selected(actions[index])
        }.show()
    }
    fun sortMenu(selected:(Boolean)->Unit){
        AlertDialog.Builder(activity).setTitle(R.string.sort_desktop_apps)
            .setItems(arrayOf(activity.getString(R.string.sort_by_category),activity.getString(R.string.sort_alphabetical))){_,index->
                selected(index==0)
            }.show()
    }
    fun confirm(title:Int,message:String,confirmed:()->Unit){
        AlertDialog.Builder(activity).setTitle(title).setMessage(message)
            .setPositiveButton(android.R.string.ok){_,_->confirmed()}
            .setNegativeButton(android.R.string.cancel,null).show()
    }
    fun appearance(canExtract:Boolean,canPanel:Boolean,selected:(FolderAppearanceAction)->Unit){
        val actions=FolderAppearanceAction.available(canExtract,canPanel)
        AlertDialog.Builder(activity).setTitle(R.string.folder_appearance)
            .setItems(actions.map{activity.getString(it.label)}.toTypedArray()){_,index->selected(actions[index])}.show()
    }
    fun symbol(selected:(String?)->Unit){
        val keys=FolderSymbols.keys
        val names=(listOf(activity.getString(R.string.folder_symbol_auto))+keys.map{FolderIconDrawable.label(activity,it)}).toTypedArray()
        AlertDialog.Builder(activity).setItems(names){_,index->selected(keys.getOrNull(index-1))}.show()
    }
    fun color(selected:(Int)->Unit){
        val palette=intArrayOf(0xff80cbc4.toInt(),0xff90caf9.toInt(),0xffce93d8.toInt(),0xffffcc80.toInt(),0xffef9a9a.toInt())
        val names=palette.map{String.format(Locale.ROOT,"#%06X",it and 0xffffff)}.toTypedArray()
        AlertDialog.Builder(activity).setItems(names){_,index->selected(palette[index])}.show()
    }
    fun appIcon(labels:List<String>,selected:(Int)->Unit){
        AlertDialog.Builder(activity).setItems(labels.toTypedArray()){_,index->selected(index)}.show()
    }
    fun panelSize(sizes:FolderPanelChoices,initialWidth:Int,initialHeight:Int,selected:(Int,Int)->Unit){
        val container=LinearLayout(activity).apply{orientation=LinearLayout.VERTICAL}
        fun chooser(title:Int,values:List<Int>,initial:Int):Spinner{
            container.addView(text(activity.getString(title)))
            return Spinner(activity).apply{
                adapter=ArrayAdapter(activity,android.R.layout.simple_spinner_dropdown_item,values)
                setSelection(FolderPanelChoices.selectedIndex(values,initial));container.addView(this)
            }
        }
        val width=chooser(R.string.folder_panel_columns,sizes.widths,initialWidth)
        val height=chooser(R.string.folder_panel_rows,sizes.heights,initialHeight)
        container.addView(text(activity.getString(R.string.folder_panel_hint)))
        AlertDialog.Builder(activity).setTitle(R.string.folder_panel_size).setView(container)
            .setPositiveButton(android.R.string.ok){_,_->
                val columns=sizes.widths.getOrNull(width.selectedItemPosition)
                val rows=sizes.heights.getOrNull(height.selectedItemPosition)
                if(columns!=null&&rows!=null)selected(columns,rows)
            }.setNegativeButton(android.R.string.cancel,null).show()
    }
    fun modes(current:FolderAccess,selected:(Int?)->Unit){
        val checked=booleanArrayOf(current.flat,current.continuous,current.row)
        val labels=arrayOf(activity.getString(R.string.flat_folder),activity.getString(R.string.quick_enabled),activity.getString(R.string.quick_row))
        AlertDialog.Builder(activity).setTitle(R.string.folder_modes)
            .setMultiChoiceItems(labels,checked){_,index,value->checked[index]=value}
            .setPositiveButton(android.R.string.ok){_,_->selected(FolderAccess(checked[0],checked[1],checked[2]).mask())}
            .setNeutralButton(R.string.folder_inherit){_,_->selected(null)}
            .setNegativeButton(android.R.string.cancel,null).show()
    }
}
