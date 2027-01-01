// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.dpsmpx.dplauncher.core.SwitcherSelection
import kotlin.math.roundToInt

internal sealed interface SwitchTarget {
    object Home : SwitchTarget
    object Overview : SwitchTarget
    object Stay : SwitchTarget
    object Cancel : SwitchTarget
    class App(val card: NavigationRecents.Card) : SwitchTarget
}

/** While held, the original strip owns the touch stream. Only an explicit
 * Stay release makes this window touchable. No data from other windows. */
internal class NavigationSwitcherView(context: Context, private val choose: (SwitchTarget) -> Unit) :
    FrameLayout(context) {
    private val density = resources.displayMetrics.density
    private fun dp(value: Int) = (value * density).roundToInt()
    private val dark = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    private val surface = if (dark) 0xff1d2027.toInt() else 0xfff6f7ff.toInt()
    private val ink = if (dark) 0xffeef0fa.toInt() else 0xff181c27.toInt()
    private val accent = if (dark) 0xffb5ccff.toInt() else 0xff254fa8.toInt()
    private val highlight = if (dark) 0xff334b76.toInt() else 0xffdbe5ff.toInt()
    private val panel = LinearLayout(context)
    private val rows = LinearLayout(context)
    private val scroll = ScrollView(context)
    private val selection = SwitcherSelection<View>(dp(10).toFloat())
    private val bounds = Rect()
    private val location = IntArray(2)
    private var lastX = 0f
    private var lastY = 0f
    private var alignBottom = true
    private val stay: TextView
    var pinned = false
        private set

    private fun round(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun label(id: Int) = TextView(context).apply {
        text = AppLanguage.text(context,id)
        setTextColor(ink)
        textSize = 14f
        gravity = Gravity.CENTER
        setPadding(dp(6),dp(4),dp(6),dp(4))
    }

    private fun button(id: Int, target: SwitchTarget) = label(id).apply {
        tag = target
        minHeight = dp(48)
        isFocusable = true
        setTextColor(accent)
        background = android.graphics.drawable.StateListDrawable().apply {
            for (state in intArrayOf(android.R.attr.state_selected,android.R.attr.state_pressed,android.R.attr.state_focused))
                addState(intArrayOf(state),round(highlight,16))
            addState(intArrayOf(),round(Color.TRANSPARENT,16))
        }
        setOnClickListener { if (pinned) choose(target) }
    }

    init {
        setBackgroundColor(0x66000000)
        setOnClickListener { if (pinned) choose(SwitchTarget.Cancel) }
        panel.orientation = LinearLayout.VERTICAL
        panel.setPadding(dp(10),dp(8),dp(10),dp(8))
        panel.background = round(surface,26)
        panel.isClickable = true
        panel.elevation = dp(8).toFloat()
        addView(panel,LayoutParams(-1,-1,Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
        panel.addView(label(R.string.nav_switcher_history).apply {
            textSize = 13f
            markAsHeading()
        },LinearLayout.LayoutParams(-1,-2))
        rows.orientation = LinearLayout.VERTICAL
        rows.gravity = Gravity.BOTTOM
        scroll.isFillViewport = true
        scroll.addView(rows,LayoutParams(-1,-2))
        panel.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        val navigation = LinearLayout(context)
        navigation.addView(button(R.string.nav_action_home,SwitchTarget.Home),LinearLayout.LayoutParams(0,-1,1f))
        navigation.addView(button(R.string.nav_switcher_overview,SwitchTarget.Overview),LinearLayout.LayoutParams(0,-1,1f))
        panel.addView(navigation,LinearLayout.LayoutParams(-1,-2))
        val controls = LinearLayout(context)
        controls.addView(button(R.string.nav_switcher_hide,SwitchTarget.Cancel),LinearLayout.LayoutParams(0,-1,1f))
        stay = button(R.string.nav_switcher_stay,SwitchTarget.Stay)
        controls.addView(stay,LinearLayout.LayoutParams(0,-1,1f))
        panel.addView(controls,LinearLayout.LayoutParams(-1,-2))
        rows.addView(label(R.string.nav_carousel_loading))
    }

    private fun TextView.markAsHeading() {
        if (android.os.Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val windowWidth = MeasureSpec.getSize(widthMeasureSpec)
        val windowHeight = MeasureSpec.getSize(heightMeasureSpec)
        val pad = if (windowHeight < dp(400)) dp(4) else dp(16)
        panel.layoutParams.apply {
            this.width = minOf(dp(420),windowWidth-2*pad).coerceAtLeast(1)
            this.height = minOf(dp(600),windowHeight-2*pad).coerceAtLeast(1)
            (this as LayoutParams).bottomMargin = pad
        }
        super.onMeasure(widthMeasureSpec,heightMeasureSpec)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed,left,top,right,bottom)
        if (alignBottom) {
            scroll.scrollTo(0,rows.height)
            alignBottom = false
        }
    }

    fun showHistory(cards: List<NavigationRecents.Card>, allowed: Boolean) {
        // Keep a deliberate hover over stationary controls during a late load.
        if (selection.selected == null || selection.selected?.tag is SwitchTarget.App) clearSelection()
        rows.removeAllViews()
        if (!allowed || cards.isEmpty()) {
            rows.addView(label(if (allowed) R.string.nav_feedback_empty else R.string.nav_switcher_no_access))
        } else for (card in cards.asReversed()) {
            val row = button(R.string.nav_switcher_history,SwitchTarget.App(card)).apply {
                text = card.label
                textSize = 16f
                setTextColor(ink)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                setPaddingRelative(dp(14),dp(6),dp(14),dp(6))
                compoundDrawablePadding = dp(14)
                card.icon.setBounds(0,0,dp(34),dp(34))
                setCompoundDrawablesRelative(card.icon,null,null,null)
            }
            rows.addView(row,LinearLayout.LayoutParams(-1,-2))
        }
        alignBottom = true
    }

    private fun clearSelection() {
        selection.selected?.isSelected = false
        selection.reset(lastX,lastY)
    }

    private fun containsPoint(view: View, x: Int, y: Int): Boolean {
        if (!view.isShown || !view.getGlobalVisibleRect(bounds)) return false
        return bounds.contains(x,y)
    }

    // Global visible rectangles use root-view coordinates, not display coordinates.
    private fun hit(rawX: Float, rawY: Float, allowScroll: Boolean): View? {
        if (!isAttachedToWindow || isLayoutRequested || !rawX.isFinite() || !rawY.isFinite()) return null
        getLocationOnScreen(location)
        val x = (rawX-location[0]).toInt()
        val y = (rawY-location[1]).toInt()
        if (containsPoint(scroll,x,y)) {
            val edge = minOf(dp(20),scroll.height/4)
            val direction = when {
                y < bounds.top+edge -> -1
                y >= bounds.bottom-edge -> 1
                else -> 0
            }
            if (direction != 0 && scroll.canScrollVertically(direction)) {
                if (allowScroll) {
                    scroll.scrollBy(0,direction*dp(10))
                    clearSelection()
                }
                return null
            }
        }
        for (i in 0 until panel.childCount) {
            val group = if (panel.getChildAt(i) === scroll) rows else panel.getChildAt(i) as? LinearLayout ?: continue
            for (j in 0 until group.childCount) {
                val v = group.getChildAt(j)
                if (v.tag is SwitchTarget && containsPoint(v,x,y)) return v
            }
        }
        return null
    }

    fun begin(x: Float, y: Float) {
        lastX = x
        lastY = y
        clearSelection()
    }

    fun point(x: Float, y: Float, tick: Boolean) {
        lastX = x
        lastY = y
        val target = hit(x,y,tick)
        val previous = selection.selected
        selection.move(x,y,target)
        if (previous !== selection.selected) {
            previous?.isSelected = false
            selection.selected?.isSelected = true
            invalidate()
        }
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        selection.presented()
    }

    fun release(x: Float,y: Float) =
        selection.release(hit(x,y,false))?.tag as? SwitchTarget ?: SwitchTarget.Cancel

    fun pin() {
        clearSelection()
        pinned = true
        stay.visibility = GONE
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (pinned && event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) choose(SwitchTarget.Cancel)
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (!hasWindowFocus && pinned) post { choose(SwitchTarget.Cancel) }
    }
}
