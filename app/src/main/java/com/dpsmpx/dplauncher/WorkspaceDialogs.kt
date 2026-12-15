// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.Activity
import android.app.AlertDialog
import android.widget.*
import com.dpsmpx.dplauncher.core.FolderAccess
import com.dpsmpx.dplauncher.core.FolderSymbols
import com.dpsmpx.dplauncher.core.FolderOpenStyle
import com.dpsmpx.dplauncher.core.FolderOpenPosition
import java.util.Locale

/** Activity-scoped presentation. HOME retains workspace mutation, lock checks, capacity and rendering. */
internal class WorkspaceDialogs(private val activity:Activity,private val text:(String)->TextView){
    fun name(initial:String,action:(String)->Unit){
        val edit=EditText(activity).apply{setText(initial)}
        AlertDialog.Builder(activity).setTitle(R.string.folder_name).setView(edit)
            .setPositiveButton(android.R.string.ok){_,_->action(edit.text.toString())}
            .setNegativeButton(android.R.string.cancel,null).show()
    }

    fun emptyMenu(root:Boolean,locked:Boolean,canExtract:Boolean,openFolder:Boolean=false,selected:(WorkspaceMenuAction)->Unit){
        val actions=WorkspaceMenuAction.available(root,locked,canExtract,openFolder)
        AlertDialog.Builder(activity).setItems(actions.map{activity.getString(it.label)}.toTypedArray()){_,index->
            selected(actions[index])
        }.show()
    }
    fun openFolderStyle(current:FolderOpenStyle,selected:(FolderOpenStyle?)->Unit){
        val dp=(activity.resources.displayMetrics.density*16+.5f).toInt()
        val panel=LinearLayout(activity).apply{orientation=LinearLayout.VERTICAL;setPadding(dp,dp,dp,dp)}
        panel.addView(text(activity.getString(R.string.folder_open_color)))
        val color=EditText(activity).apply{
            isSingleLine=true;hint="#RRGGBB"
            setText(String.format(Locale.ROOT,"#%06X",current.color and 0xffffff))
            filters=arrayOf(android.text.InputFilter.LengthFilter(7))
        }
        panel.addView(color)
        val amount=text(activity.getString(R.string.folder_open_opacity,current.opacity))
        val opacity=SeekBar(activity).apply{max=100;progress=current.opacity
            contentDescription=activity.getString(R.string.folder_open_opacity,current.opacity)
            setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
                override fun onProgressChanged(bar:SeekBar?,value:Int,fromUser:Boolean){
                    amount.text=activity.getString(R.string.folder_open_opacity,value)
                    contentDescription=amount.text
                }
                override fun onStartTrackingTouch(bar:SeekBar?){}
                override fun onStopTrackingTouch(bar:SeekBar?){}
            })
        }
        panel.addView(amount);panel.addView(opacity)
        val outline=CheckBox(activity).apply{setText(R.string.folder_open_outline);isChecked=current.outline}
        panel.addView(outline)
        val dialog=AlertDialog.Builder(activity).setTitle(R.string.folder_open_style)
            .setView(ScrollView(activity).apply{addView(panel)})
            .setPositiveButton(android.R.string.ok,null)
            .setNeutralButton(R.string.folder_open_reset){_,_->selected(null)}
            .setNegativeButton(android.R.string.cancel,null).create()
        dialog.setOnShowListener{
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{
                val parsed=FolderOpenStyle.parseColor(color.text.toString())
                if(parsed==null){color.error=activity.getString(R.string.folder_open_color_invalid);return@setOnClickListener}
                selected(FolderOpenStyle(parsed,opacity.progress,outline.isChecked));dialog.dismiss()
            }
        }
        dialog.show()
    }
    fun openFolderPosition(current:FolderOpenPosition,selected:(FolderOpenPosition)->Unit){
        val values=FolderOpenPosition.entries
        val labels=values.map{activity.getString(when(it){
            FolderOpenPosition.BOTTOM->R.string.folder_position_bottom
            FolderOpenPosition.CENTER->R.string.folder_position_center
            FolderOpenPosition.TOP->R.string.folder_position_top
            FolderOpenPosition.FULL->R.string.folder_position_full
        })}.toTypedArray()
        AlertDialog.Builder(activity).setTitle(R.string.folder_open_position)
            .setSingleChoiceItems(labels,current.ordinal){d,i->values.getOrNull(i)?.let(selected);d.dismiss()}
            .setNegativeButton(android.R.string.cancel,null).show()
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
