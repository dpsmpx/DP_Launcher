// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.Activity
import android.app.AlertDialog
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import com.dpsmpx.dplauncher.core.*

/** Modal presentation only: a draft can never mutate records without HOME approval. */
internal class WidgetPlacementDialogs(private val activity:Activity,private val dp:(Int)->Int){
    private fun coordinates(cell:WidgetGridCell,columns:Int)=activity.getString(R.string.widget_grid_coordinates,
        cell.anchor/columns+1,cell.anchor%columns+1,cell.columns,cell.rows)
    fun positions(choices:List<WidgetAnchorChoice>,selected:Int?,choose:(Int)->Unit){
        val rows=choices.toList()
        AlertDialog.Builder(activity).setTitle(R.string.widget_grid_place)
            .setSingleChoiceItems(rows.map{coordinates(it.cell,it.gridColumns)}.toTypedArray(),
                rows.indexOfFirst{it.cell.anchor==selected}){dialog,index->
                dialog.dismiss()
                if(!activity.isFinishing&&!activity.isDestroyed)rows.getOrNull(index)?.let{choose(it.cell.anchor)}
            }.setNegativeButton(android.R.string.cancel,null).show()
    }
    fun grid(metrics:GridMetrics,occupied:Set<Int>,initial:WidgetGridCell,horizontal:Boolean,vertical:Boolean,
        validate:(WidgetGridCell)->Boolean,commit:(WidgetGridCell)->Boolean){
        var draft=initial
        var valid=false
        val box=LinearLayout(activity).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(16),dp(8),dp(16),dp(8))}
        box.addView(TextView(activity).apply{setText(R.string.widget_grid_edit_hint)})
        val status=TextView(activity).apply{gravity=Gravity.CENTER}
        val editor=WidgetGridEditorView(activity,metrics,occupied.toSet(),initial,horizontal,vertical){rect->
            draft=rect;valid=validate(rect)
            status.text=if(valid)coordinates(rect,metrics.columns) else activity.getString(R.string.widget_no_space)
            valid
        }
        editor.contentDescription=activity.getString(R.string.widget_grid_edit_hint)+" "+activity.getString(R.string.widget_keyboard_hint)
        box.addView(editor,LinearLayout.LayoutParams(-1,dp(360)))
        box.addView(status)
        val dialog=AlertDialog.Builder(activity).setTitle(R.string.widget_grid_edit).setView(box)
            .setPositiveButton(android.R.string.ok,null).setNegativeButton(android.R.string.cancel,null).create()
        editor.onValidityChanged={ok->dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.isEnabled=ok}
        dialog.setOnShowListener{
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled=editor.isDraftValid()
            editor.requestFocus()
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{
                if(valid&&!activity.isDestroyed&&!activity.isFinishing&&commit(draft))dialog.dismiss()
            }
        }
        dialog.setOnDismissListener{editor.onValidityChanged=null}
        dialog.show()
    }
}
