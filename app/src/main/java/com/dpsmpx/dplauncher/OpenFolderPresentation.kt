// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.LinearLayout
import com.dpsmpx.dplauncher.core.FolderOpenPosition
import com.dpsmpx.dplauncher.core.FolderOpenStyle

/** Only the full opened-folder surface uses this layout. Embedded folder
 * panels retain their original rendering and placement. */
internal object OpenFolderPresentation{
    fun attach(root:LinearLayout,position:FolderOpenPosition,style:FolderOpenStyle,
               textColor:Int,onEmpty:()->Unit):LinearLayout{
        val context=root.context
        val density=context.resources.displayMetrics.density
        fun params(weight:Int)=LinearLayout.LayoutParams(-1,0,weight.toFloat())
        fun spacer(weight:Int){
            if(weight>0)root.addView(View(context).apply{
                importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
            },params(weight))
        }
        spacer(position.before)
        val panel=LinearLayout(context).apply{
            orientation=LinearLayout.VERTICAL
            background=GradientDrawable().apply{
                setColor(style.fillArgb())
                cornerRadius=12*density
                if(style.outline)setStroke(density.toInt().coerceAtLeast(1),
                    (textColor and 0xffffff) or 0x44000000)
            }
            setOnLongClickListener{onEmpty();true}
        }
        root.addView(panel,params(position.body))
        spacer(position.after)
        return panel
    }
}
