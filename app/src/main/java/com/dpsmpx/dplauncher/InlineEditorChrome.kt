// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.dpsmpx.dplauncher.core.GridMetrics
import com.dpsmpx.dplauncher.core.WidgetGridCell

/** Presentation shared by the widget and expanded-folder editors.
 * HOME retains validation, focus restoration, persistence and refresh ownership. */
internal class InlineEditorChrome(private val context:Context,private val metrics:GridMetrics,
    private val hint:Int,secondaryLabel:Int){
    val layer=FrameLayout(context)
    private val bar=LinearLayout(context).apply{
        orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL
        setBackgroundColor(0xe6203039.toInt())
    }
    private fun button(label:Int)=Button(context).apply{setText(label);isAllCaps=false}
    private val cancelButton=button(android.R.string.cancel)
    val applyButton=button(R.string.widget_inline_apply)
    private val secondaryButton=button(secondaryLabel)
    private val status=TextView(context).apply{setTextColor(Color.WHITE);textSize=12f;gravity=Gravity.CENTER}
    fun describe(rect:WidgetGridCell,valid:Boolean){
        status.text=if(valid)context.getString(R.string.widget_grid_coordinates,rect.anchor/metrics.columns+1,
            rect.anchor%metrics.columns+1,rect.columns,rect.rows) else context.getString(R.string.widget_no_space)
        applyButton.isEnabled=valid
    }
    fun populate(editor:WidgetInlineEditorView,root:View,decor:View,host:View,viewport:View,
        cancel:()->Unit,secondary:()->Unit){
        editor.contentDescription=context.getString(hint)+" "+context.getString(R.string.widget_keyboard_hint)
        layer.addView(editor,FrameLayout.LayoutParams(-1,-1))
        bar.addView(cancelButton,LinearLayout.LayoutParams(-2,-2))
        bar.addView(status,LinearLayout.LayoutParams(0,-2,1f))
        bar.addView(secondaryButton,LinearLayout.LayoutParams(-2,-2))
        bar.addView(applyButton,LinearLayout.LayoutParams(-2,-2))
        val bounds=WindowHitBounds.visible(decor,host)
        val vp=WindowHitBounds.visible(decor,viewport)
        val toolbarTop=bounds!=null&&vp!=null&&bounds.centerY()>vp.centerY()
        layer.addView(bar,FrameLayout.LayoutParams(-1,-2,if(toolbarTop)Gravity.TOP else Gravity.BOTTOM).apply{
            topMargin=root.paddingTop
            bottomMargin=root.paddingBottom
        })
        describe(editor.draft,editor.valid)
        cancelButton.setOnClickListener{cancel()}
        secondaryButton.setOnClickListener{secondary()}
    }
}
