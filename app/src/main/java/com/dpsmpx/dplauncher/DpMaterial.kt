// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.AlertDialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import com.dpsmpx.dplauncher.core.MaterialScheme
import kotlin.math.roundToInt

/** Material 3 roles for the existing platform Views. No global Activity or drawable cache. */
internal class DpMaterial(private val context: Context, val light: Boolean = lightUi(context)) {
    val colors = MaterialScheme.resolve(light,systemColors())
    // Long lists share drawable definitions, never the active/pressed state.
    private val backgrounds = mutableMapOf<Action,android.graphics.drawable.Drawable.ConstantState>()
    enum class Type(val sp: Float, val medium: Boolean = false) {
        TITLE(22f), SECTION(16f,true), BODY(16f), SUPPORT(14f), LABEL(14f,true)
    }
    enum class Action { FILLED, TONAL, TEXT, ROW, DANGER }

    companion object {
        fun lightUi(context: Context) = context.getSharedPreferences("ui",Context.MODE_PRIVATE)
            .getString("uiTheme","DARK") == "LIGHT"
        private val medium = Typeface.create("sans-serif-medium",Typeface.NORMAL)
    }

    private fun systemColors(): MaterialScheme? {
        if (Build.VERSION.SDK_INT < 31) return null
        return runCatching {
            val base = MaterialScheme.resolve(light)
            fun color(day: Int, night: Int) = context.getColor(if (light) day else night)
            val surface = color(android.R.color.system_neutral1_10,android.R.color.system_neutral1_900)
            val primary = color(android.R.color.system_accent1_600,android.R.color.system_accent1_200)
            base.copy(surface=surface,container=if (light) Color.WHITE else MaterialScheme.blend(primary,surface,7),
                onSurface=color(android.R.color.system_neutral1_900,android.R.color.system_neutral1_100),
                secondaryText=color(android.R.color.system_neutral2_700,android.R.color.system_neutral2_200),
                primary=primary,onPrimary=color(android.R.color.system_accent1_0,android.R.color.system_accent1_800),
                tonal=color(android.R.color.system_accent1_100,android.R.color.system_accent1_700),
                onTonal=color(android.R.color.system_accent1_900,android.R.color.system_accent1_100))
        }.getOrNull()
    }

    fun dp(value: Int) = (value * context.resources.displayMetrics.density).roundToInt()
    fun shape(color: Int, radius: Int, outline: Int? = null) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
        if (outline != null) setStroke(dp(2),outline)
    }

    fun type(view: TextView, role: Type, color: Int = colors.onSurface) = with(view) {
        textSize = role.sp
        typeface = if (role.medium) medium else Typeface.DEFAULT
        setTextColor(color)
        if (Build.VERSION.SDK_INT >= 28) {
            isFallbackLineSpacing = true
            isAccessibilityHeading = role == Type.TITLE || role == Type.SECTION
        }
    }

    fun text(role: Type, color: Int = colors.onSurface) = TextView(context).also { type(it,role,color) }

    fun column() = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    fun card() = column().apply {
        background = shape(colors.container,20)
        setPadding(dp(12),dp(8),dp(12),dp(12))
        layoutParams = fullWidth(10)
    }
    fun fullWidth(top: Int = 0) = LinearLayout.LayoutParams(-1,-2).apply { topMargin = dp(top) }

    private fun states(disabled: Int, active: Int, idle: Int) =
        ColorStateList(arrayOf(intArrayOf(-android.R.attr.state_enabled),intArrayOf(android.R.attr.state_checked),intArrayOf()),
            intArrayOf(disabled,active,idle))

    fun button(action: Action = Action.TONAL) = Button(context).also { style(it,action) }

    private fun style(view: Button, action: Action) = with(view) {
        val (fill,ink) = when (action) {
            Action.FILLED -> colors.primary to colors.onPrimary
            Action.TONAL -> colors.tonal to colors.onTonal
            Action.DANGER -> colors.error to colors.onError
            Action.ROW -> colors.container to colors.onSurface
            Action.TEXT -> Color.TRANSPARENT to colors.primary
        }
        val row = action == Action.ROW
        val radius = if (row) 16 else 28
        val pressed = if (row || action == Action.TEXT) colors.tonal else MaterialScheme.blend(ink,fill,10)
        stateListAnimator = null
        elevation = 0f
        isAllCaps = false
        setSingleLine(false)
        minHeight = dp(if (row) 56 else 48)
        minWidth = 0
        gravity = Gravity.CENTER_VERTICAL or if (row) Gravity.START else Gravity.CENTER_HORIZONTAL
        setPaddingRelative(dp(14),dp(8),dp(14),dp(8))
        type(this,if (row) Type.BODY else Type.LABEL,ink)
        val active = if (row || action == Action.TEXT) colors.onTonal else ink
        setTextColor(ColorStateList(arrayOf(intArrayOf(-android.R.attr.state_enabled),
            intArrayOf(android.R.attr.state_selected),intArrayOf(android.R.attr.state_pressed),
            intArrayOf(android.R.attr.state_focused),intArrayOf(android.R.attr.state_hovered),intArrayOf()),
            intArrayOf(colors.secondaryText,active,active,active,active,ink)))
        backgroundTintList = null
        background = backgrounds[action]?.newDrawable(resources) ?: StateListDrawable().apply {
            addState(intArrayOf(-android.R.attr.state_enabled),shape(colors.quiet,radius))
            addState(intArrayOf(android.R.attr.state_focused),shape(pressed,radius,active))
            addState(intArrayOf(android.R.attr.state_selected),shape(pressed,radius,active))
            addState(intArrayOf(android.R.attr.state_pressed),shape(pressed,radius))
            addState(intArrayOf(android.R.attr.state_hovered),shape(pressed,radius))
            addState(intArrayOf(),shape(fill,radius))
            constantState?.let { backgrounds[action] = it }
        }
    }

    fun toggle() = Switch(context).apply {
        type(this,Type.BODY)
        minHeight = dp(56)
        setSingleLine(false)
        switchPadding = dp(12)
        setPaddingRelative(dp(12),dp(8),dp(12),dp(8))
        setTextColor(states(colors.secondaryText,colors.onSurface,colors.onSurface))
        thumbTintList = states(colors.outline,colors.onPrimary,colors.onSurface)
        trackTintList = states(colors.quiet,colors.primary,colors.outline)
    }

    /** Opaque rows need their own visible list selection, including keyboard focus. */
    fun selectable(radius: Int = 16, fill: Int = colors.container) = StateListDrawable().apply {
        addState(intArrayOf(-android.R.attr.state_enabled),shape(colors.surface,radius))
        addState(intArrayOf(android.R.attr.state_focused),shape(fill,radius,colors.primary))
        addState(intArrayOf(android.R.attr.state_selected),shape(fill,radius,colors.primary))
        addState(intArrayOf(android.R.attr.state_pressed),shape(colors.quiet,radius))
        addState(intArrayOf(android.R.attr.state_hovered),shape(colors.quiet,radius))
        addState(intArrayOf(),shape(fill,radius))
    }

    fun input() = EditText(context).apply {
        type(this,Type.BODY)
        backgroundTintList = null
        background = selectable()
        minHeight = dp(52)
        setPaddingRelative(dp(14),dp(10),dp(14),dp(10))
        setHintTextColor(colors.secondaryText)
        highlightColor = colors.tonal
    }

    fun radio(label: String) = RadioButton(context).apply {
        type(this,Type.BODY)
        text = label
        minHeight = dp(52)
        setSingleLine(false)
        isAllCaps = false
        buttonTintList = states(colors.outline,colors.primary,colors.secondaryText)
        background = selectable()
        setPaddingRelative(dp(8),dp(10),dp(12),dp(10))
    }

    /** Long labels may wrap, and only an explicit click commits a selection. */
    fun choose(title: Int, labels: List<String>, current: Int, selected: (Int) -> Unit): AlertDialog {
        val group = RadioGroup(context).apply {
            orientation = RadioGroup.VERTICAL
            setPadding(dp(16),dp(8),dp(16),dp(8))
        }
        val dialog = AlertDialog.Builder(context).setTitle(title)
            .setView(ScrollView(context).apply { addView(group) })
            .setNegativeButton(android.R.string.cancel,null).create()
        for ((index,label) in labels.withIndex()) {
            val item = radio(label).apply {
                id = View.generateViewId()
                setOnClickListener {
                    dialog.dismiss()
                    selected(index)
                }
            }
            group.addView(item,RadioGroup.LayoutParams(-1,-2))
            if (index == current) group.check(item.id)
        }
        dialog.show()
        return dialog
    }

    /** Keep native Spinner selection and accessibility, including draft edits. */
    fun dropdown(title: Int, labels: List<String>) = Spinner(context).apply {
        contentDescription = context.getString(title)
        minimumHeight = dp(52)
        adapter = object : ArrayAdapter<String>(context,android.R.layout.simple_spinner_item,labels) {
            private fun render(index: Int, recycled: View?, collapsed: Boolean): TextView {
                val row = recycled as? TextView ?: text(Type.BODY)
                row.text = labels[index]
                row.minHeight = dp(48)
                row.gravity = Gravity.CENTER_VERTICAL or Gravity.START
                row.setPaddingRelative(dp(12),dp(8),dp(12),dp(8))
                row.setSingleLine(false)
                row.background = if (collapsed) null else selectable(8)
                return row
            }
            override fun getView(position: Int, convertView: View?, parent: ViewGroup) =
                render(position,convertView,true)
            override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup) =
                render(position,convertView,false)
        }
    }

    fun section(label: String) = text(Type.SECTION,colors.primary).apply {
        text = label
        setPaddingRelative(dp(12),dp(16),dp(12),dp(6))
    }
}
