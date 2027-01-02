// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Intent
import android.content.res.Configuration
import android.view.ContextThemeWrapper
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.RadioButton
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.SearchMode
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale

@RunWith(AndroidJUnit4::class)
class MaterialSearchTest {
    private val inst = InstrumentationRegistry.getInstrumentation()

    @Test fun longPrefixFitsAndEmptyGuidanceNeverBecomesAnAction() {
        inst.runOnMainSync {
            for (day in listOf(true,false)) for (language in listOf("ru","en"))
                for ((w,h,scale) in listOf(Triple(320,480,1f),Triple(360,640,2f),Triple(640,280,2f))) {
                    val config = Configuration(inst.targetContext.resources.configuration).apply {
                        fontScale = scale
                        screenWidthDp = w
                        screenHeightDp = h
                        setLocale(Locale.forLanguageTag(language))
                    }
                    val context = ContextThemeWrapper(inst.targetContext.createConfigurationContext(config),
                        if (day) R.style.AppThemeLight else R.style.AppTheme)
                    val ui = DpMaterial(context,day)
                    val root = ui.column().apply { layoutDirection = View.LAYOUT_DIRECTION_LTR }
                    val screen = MaterialSearch(context,ui)
                    screen.attach(root)
                    screen.mode(SearchMode.SHORTCUTS,context.getString(R.string.search_hint_shortcuts))
                    screen.query.setText("Android")
                    screen.showEmpty(true,false)
                    fun exact(dp: Int) = View.MeasureSpec.makeMeasureSpec(ui.dp(dp),View.MeasureSpec.EXACTLY)
                    root.measure(exact(w),exact(h))
                    root.layout(0,0,root.measuredWidth,root.measuredHeight)
                    assertEquals(1,screen.prefix.lineCount)
                    assertTrue(screen.prefix.height >= ui.dp(48))
                    assertTrue(screen.query.width >= ui.dp(96))
                    assertTrue(screen.clear.width >= ui.dp(48))
                    assertTrue(screen.results.height >= ui.dp(48))
                    val tip = requireNotNull(root.findViewById<TextView>(R.id.search_empty_hint))
                    assertEquals(context.getString(R.string.search_no_matches),tip.text.toString())
                    assertEquals(0,screen.results.count)
                    assertFalse(screen.results.focusFirstResult())
                    assertFalse(tip.isClickable)
                    if (language == "ru" && w == 320)
                        recordMaterialExample(root,"search-empty-"+if (day) "light" else "dark")
                    screen.clear.performClick()
                    assertEquals("",screen.query.text.toString())
                    screen.showEmpty(true,true)
                    assertEquals(context.getString(R.string.search_idle),tip.text.toString())
                    val warning = screen.message(null,SearchRow.ContactUnavailable,false,"Offline")
                    assertFalse(warning.isEnabled)
                    assertEquals(ui.colors.error,warning.currentTextColor)
                    val history = screen.message(warning,SearchRow.History("Android"),true,"Android")
                    assertSame(warning,history)
                    assertTrue(history.isEnabled)
                    assertEquals(ui.colors.onSurface,history.currentTextColor)
                    assertEquals(R.drawable.ic_dp_history,history.tag)
                }
        }
    }

    private fun View.options(): List<RadioButton> = when (this) {
        is RadioButton -> listOf(this)
        is ViewGroup -> (0 until childCount).flatMap { getChildAt(it).options() }
        else -> emptyList()
    }

    @Test fun modePickerCommitsOnlyOnClickAndArrowsSkipStatusWithoutRunningAnAction() {
        val intent = Intent(inst.targetContext,NavigationProbeActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val activity = inst.startActivitySync(intent) as NavigationProbeActivity
        lateinit var screen: MaterialSearch
        var opened = 0
        try {
            inst.runOnMainSync {
                val ui = DpMaterial(activity)
                val root = ui.column()
                screen = MaterialSearch(activity,ui)
                screen.attach(root)
                screen.mode(SearchMode.FULL,"Find")
                screen.results.adapter = object : BaseAdapter() {
                    override fun getCount() = 2
                    override fun areAllItemsEnabled() = false
                    override fun isEnabled(position: Int) = position == 1
                    override fun getItemId(position: Int) = position.toLong()
                    override fun getItem(position: Int): SearchRow =
                        if (position == 0) SearchRow.ContactLoading else SearchRow.History("Android")
                    override fun getView(position: Int, recycled: View?, parent: ViewGroup) =
                        screen.message(recycled,getItem(position),isEnabled(position),
                            if (position == 0) "Loading" else "Android")
                }
                screen.results.setOnItemClickListener { _,_,_,_ -> opened++ }
                activity.setContentView(root)
                screen.query.requestFocus()
            }
            inst.waitForIdleSync()
            fun arrow(code: Int) {
                inst.runOnMainSync {
                    activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN,code))
                    activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP,code))
                }
                inst.waitForIdleSync()
            }
            arrow(KeyEvent.KEYCODE_DPAD_DOWN)
            inst.runOnMainSync {
                assertTrue(screen.results.hasFocus())
                assertEquals(1,screen.results.selectedItemPosition)
            }
            arrow(KeyEvent.KEYCODE_DPAD_UP)
            inst.runOnMainSync {
                assertTrue(screen.query.hasFocus())
                assertEquals(0,opened)
                val dialogs = SearchSettingsDialogs(activity,DpMaterial(activity))
                val chosen = mutableListOf<SearchMode>()
                fun show() = dialogs.chooseMode(SearchMode.APPS) { chosen.add(it) }
                show().cancel()
                assertTrue(chosen.isEmpty())
                val picker = show()
                val items = requireNotNull(picker.window).decorView.options()
                assertEquals(SearchMode.entries.size,items.size)
                assertSame(items[SearchMode.APPS.ordinal],items.single { it.isChecked })
                items[SearchMode.SHORTCUTS.ordinal].performClick()
                assertFalse(picker.isShowing)
                assertEquals(listOf(SearchMode.SHORTCUTS),chosen)
            }
        } finally {
            inst.runOnMainSync { activity.finishAndRemoveTask() }
            inst.waitForIdleSync()
        }
    }
}
