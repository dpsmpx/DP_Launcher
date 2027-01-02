// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.Activity
import android.app.AlertDialog
import android.widget.*
import com.dpsmpx.dplauncher.core.*

/** Draft filter UI. No network request or worker ownership in this component. */
internal class EmbeddedFilterDialogs(private val activity:Activity,
    private val settings:EmbeddedSearchSettings,private val ui:DpMaterial){
    private fun dp(value:Int)=ui.dp(value)
    class EmbeddedFilterControls(val category:Spinner,val period:Spinner,val safe:Spinner){
        fun selected()=EmbeddedSearchOptions(
            EmbeddedPeriod.entries.getOrNull(period.selectedItemPosition)?:EmbeddedPeriod.ANY,
            EmbeddedSafeSearch.entries.getOrNull(safe.selectedItemPosition)?:EmbeddedSafeSearch.MODERATE,
            EmbeddedCategory.entries.getOrNull(category.selectedItemPosition)?:EmbeddedCategory.GENERAL)
        fun select(options:EmbeddedSearchOptions){
            category.setSelection(options.category.ordinal)
            period.setSelection(options.period.ordinal)
            safe.setSelection(options.safeSearch.ordinal)
        }
    }
    fun addEmbeddedFilterControls(panel:LinearLayout,initial:EmbeddedSearchOptions):EmbeddedFilterControls{
        fun choices(title:Int,labels:List<String>,selected:Int):Spinner{
            panel.addView(ui.section(activity.getString(title)))
            return ui.dropdown(title,labels).apply{
                setSelection(selected)
                panel.addView(this)
            }
        }
        return EmbeddedFilterControls(
            choices(R.string.search_embedded_category,EmbeddedCategory.entries.map(settings::embeddedCategoryLabel),initial.category.ordinal),
            choices(R.string.search_embedded_period,EmbeddedPeriod.entries.map(settings::embeddedPeriodLabel),initial.period.ordinal),
            choices(R.string.search_embedded_safe,EmbeddedSafeSearch.entries.map(settings::embeddedSafeLabel),initial.safeSearch.ordinal))
    }
    /** The dialog edits a draft. Reset also edits only the draft; network
     * submission remains a separate explicit action in the search list. */
    fun showEmbeddedFilters(onChanged:()->Unit,onSetup:()->Unit):AlertDialog{
        val panel=LinearLayout(activity).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(16),dp(8),dp(16),dp(8))}
        val controls=addEmbeddedFilterControls(panel,settings.embeddedOptions())
        panel.addView(ui.text(DpMaterial.Type.SUPPORT,ui.colors.secondaryText).apply{
            setText(R.string.search_embedded_filter_notice)
            setPadding(dp(8),dp(12),dp(8),dp(12))
        })
        val setup=ui.button().apply{setText(R.string.search_embedded_settings)}
        panel.addView(setup)
        val dialog=AlertDialog.Builder(activity).setTitle(R.string.search_embedded_filters)
            .setView(ScrollView(activity).apply{addView(panel)})
            .setPositiveButton(android.R.string.ok){_,_->
                val options=controls.selected()
                if(options!=settings.embeddedOptions()){
                    settings.saveOptions(options)
                    onChanged()
                }
            }.setNegativeButton(android.R.string.cancel,null)
            .setNeutralButton(R.string.search_embedded_filter_reset,null).create()
        setup.setOnClickListener{dialog.dismiss();onSetup()}
        dialog.setOnShowListener{
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener{
                controls.select(EmbeddedSearchOptions.DEFAULT)
            }
        }
        dialog.show()
        return dialog
    }
}
