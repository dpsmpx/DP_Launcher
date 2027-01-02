// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.dpsmpx.dplauncher.core.SearchLayoutPolicy
import com.dpsmpx.dplauncher.core.SearchMode

/** One instance per open command line. Query state and submission stay with HOME. */
internal class MaterialSearch(private val context: Context, private val ui: DpMaterial) {
    private val colors = ui.colors
    private fun dp(value: Int) = ui.dp(value)
    private val config = context.resources.configuration
    private val stacked = SearchLayoutPolicy.stack(config.screenWidthDp,config.fontScale)
    private val gutter = maxOf(6,(config.screenWidthDp-680)/2)
    private val primary = ColorStateList.valueOf(colors.primary)
    val query = ui.input().apply {
        id = R.id.search_query
        isSaveEnabled = false
        isSingleLine = true
        imeOptions = EditorInfo.IME_ACTION_GO or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        typeface = Typeface.MONOSPACE
        background = null
        minHeight = dp(52)
        setPaddingRelative(dp(12),dp(6),0,dp(6))
        nextFocusForwardId = R.id.search_clear
        nextFocusDownId = R.id.search_results
        isHorizontalScrollBarEnabled = false
    }
    val prefix = ui.button().apply {
        id = R.id.search_mode
        typeface = Typeface.MONOSPACE
        minWidth = 0
        minimumWidth = 0
        minHeight = dp(48)
        setPaddingRelative(dp(12),dp(6),dp(8),dp(6))
        val expand = requireNotNull(context.getDrawable(R.drawable.ic_dp_expand))
        expand.setBounds(0,0,dp(18),dp(18))
        setCompoundDrawablesRelative(null,null,expand,null)
        compoundDrawableTintList = ColorStateList.valueOf(colors.onTonal)
        compoundDrawablePadding = dp(4)
        nextFocusForwardId = R.id.search_query
        nextFocusDownId = R.id.search_query
    }
    val clear = ImageButton(context).apply {
        id = R.id.search_clear
        setImageResource(R.drawable.ic_dp_clear)
        contentDescription = context.getString(R.string.search_clear_query)
        imageTintList = ColorStateList(arrayOf(intArrayOf(-android.R.attr.state_enabled),intArrayOf()),
            intArrayOf(colors.outline,colors.primary))
        background = ui.selectable(24)
        nextFocusForwardId = R.id.search_results
        nextFocusDownId = R.id.search_results
        setOnClickListener {
            query.text.clear()
            query.requestFocus()
        }
    }
    val undo = ui.button().apply {
        setText(R.string.search_undo_hide)
        visibility = View.GONE
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
    }
    val results = SearchResultList(context).apply {
        id = R.id.search_results
        nextFocusUpId = R.id.search_query
        divider = ColorDrawable(Color.TRANSPARENT)
        dividerHeight = dp(4)
        selector = ColorDrawable(Color.TRANSPARENT)
        itemsCanFocus = true
        setPadding(0,dp(4),0,dp(4))
        clipToPadding = false
    }
    private val emptyText = ui.text(DpMaterial.Type.BODY,colors.secondaryText).apply {
        id = R.id.search_empty_hint
        gravity = Gravity.CENTER
        setPadding(dp(20),dp(20),dp(20),dp(20))
        setCompoundDrawablesRelativeWithIntrinsicBounds(0,R.drawable.ic_dp_search,0,0)
        compoundDrawableTintList = primary
        compoundDrawablePadding = dp(12)
    }
    private val empty = ScrollView(context).apply {
        visibility = View.GONE
        addView(emptyText)
    }

    private fun layout(height: Int = ViewGroup.LayoutParams.WRAP_CONTENT,weight: Float = 0f) =
        LinearLayout.LayoutParams(-1,height,weight).apply {
            marginStart = dp(gutter)
            marginEnd = dp(gutter)
            topMargin = dp(6)
        }

    fun attach(root: LinearLayout) {
        root.setBackgroundColor(colors.surface)
        val input = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(query,LinearLayout.LayoutParams(0,-2,1f))
            addView(clear,LinearLayout.LayoutParams(dp(48),dp(48)))
        }
        val command = LinearLayout(context).apply {
            orientation = if (stacked) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(prefix,LinearLayout.LayoutParams(if (stacked) -1 else -2,-2))
            addView(input,if (stacked) ui.fullWidth(4) else LinearLayout.LayoutParams(0,-2,1f))
        }
        // The entire input has one focus outline. Never shrink the clear button
        // or the input to make room for a long localized mode name.
        val outline = if (stacked) input else command
        outline.background = ui.selectable(28)
        outline.setPadding(dp(4),dp(2),dp(4),dp(2))
        input.setAddStatesFromChildren(true)
        if (!stacked) command.setAddStatesFromChildren(true)
        root.addView(command,layout())
        root.addView(undo,layout())
        root.addView(FrameLayout(context).apply {
            addView(results,FrameLayout.LayoutParams(-1,-1))
            addView(empty,FrameLayout.LayoutParams(-1,-1))
        },layout(0,1f))
        query.setOnKeyListener { _,key,event ->
            key == KeyEvent.KEYCODE_DPAD_DOWN && event.action == KeyEvent.ACTION_DOWN &&
                event.hasNoModifiers() && event.repeatCount == 0 && results.focusFirstResult()
        }
    }

    fun mode(value: SearchMode, hint: String) {
        prefix.text = value.prefix
        query.hint = hint
        val help = context.getString(if (value == SearchMode.WEB) R.string.search_engine_hint
            else R.string.search_modes_hint)
        prefix.contentDescription = context.getString(R.string.search_mode_description,value.prefix) + ". " + help
        prefix.tooltipText = help
    }

    /** Empty guidance is never an adapter item or an Enter target. */
    fun showEmpty(show: Boolean, blank: Boolean) {
        if (show) emptyText.setText(if (blank) R.string.search_idle else R.string.search_no_matches)
        empty.visibility = if (show) View.VISIBLE else View.GONE
    }

    private fun row(vertical: Boolean) = LinearLayout(context).apply {
        orientation = if (vertical) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(56)
        setPaddingRelative(dp(12),dp(6),dp(12),dp(6))
        background = ui.selectable()
    }

    fun local(icon: View) = row(false).apply {
        addView(icon,LinearLayout.LayoutParams(dp(42),dp(42)))
        addView(ui.text(DpMaterial.Type.BODY).apply {
            setPaddingRelative(dp(12),dp(4),dp(4),dp(4))
        },LinearLayout.LayoutParams(0,-2,1f))
    }

    fun contact() = row(stacked).apply {
        descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        addView(ui.text(DpMaterial.Type.BODY).apply {
            minHeight = dp(48)
            isFocusable = true
            gravity = Gravity.CENTER_VERTICAL
            setPaddingRelative(dp(6),dp(4),dp(6),dp(4))
            background = ui.selectable(12)
        },if (stacked) ui.fullWidth() else LinearLayout.LayoutParams(0,-2,1f))
        addView(ui.button().apply {
            setText(R.string.search_call)
            isFocusable = true
        },LinearLayout.LayoutParams(if (stacked) -1 else -2,-2))
    }

    fun article() = row(true).apply {
        setPaddingRelative(dp(16),dp(12),dp(16),dp(12))
        addView(ui.text(DpMaterial.Type.BODY,colors.primary).apply {
            typeface = Typeface.create("sans-serif-medium",Typeface.NORMAL)
        })
        addView(ui.text(DpMaterial.Type.SUPPORT,colors.secondaryText),ui.fullWidth(3))
        addView(ui.text(DpMaterial.Type.SUPPORT),ui.fullWidth(6))
    }

    /** The same view can represent a previous query, an action or a read-only
     * status. Always reset enabled state, icon and text when recycling it. */
    fun message(recycled: View?, item: SearchRow, enabled: Boolean, label: String): TextView {
        val icon = when (item) {
            is SearchRow.History -> R.drawable.ic_dp_history
            is SearchRow.Web -> if (item.direct) R.drawable.ic_dp_link else R.drawable.ic_dp_web
            is SearchRow.EmbeddedFilters, SearchRow.EmbeddedSetup -> R.drawable.ic_dp_filters
            SearchRow.EmbeddedCancel -> R.drawable.ic_dp_clear
            SearchRow.ContactPermission, is SearchRow.ContactMore -> R.drawable.ic_dp_people
            SearchRow.ContactRetry -> R.drawable.ic_dp_refresh
            is SearchRow.EmbeddedMore -> if (item.retry) R.drawable.ic_dp_refresh else R.drawable.ic_dp_expand
            is SearchRow.EmbeddedStatus, SearchRow.EmbeddedPageEnd -> R.drawable.ic_dp_info
            else -> if (enabled) R.drawable.ic_dp_search else R.drawable.ic_dp_info
        }
        val failure = item is SearchRow.EmbeddedStatus && item.state.isFailure ||
            item === SearchRow.ContactUnavailable
        val ink = when {
            failure -> colors.error
            !enabled -> colors.secondaryText
            item is SearchRow.History -> colors.onSurface
            else -> colors.primary
        }
        val view = recycled as? TextView ?: ui.text(DpMaterial.Type.BODY).apply {
            minHeight = dp(52)
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setPaddingRelative(dp(14),dp(10),dp(14),dp(10))
            compoundDrawablePadding = dp(12)
            background = ui.selectable()
        }
        view.isEnabled = enabled
        ui.type(view,if (enabled) DpMaterial.Type.BODY else DpMaterial.Type.SUPPORT,ink)
        if (view.tag != icon) {
            view.setCompoundDrawablesRelativeWithIntrinsicBounds(icon,0,0,0)
            view.tag = icon
        }
        view.compoundDrawableTintList = if (enabled) primary else ColorStateList.valueOf(ink)
        view.text = label
        return view
    }
}
