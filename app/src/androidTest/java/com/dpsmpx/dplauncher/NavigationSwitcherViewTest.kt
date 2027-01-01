// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.ScrollView
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.roundToInt

@RunWith(AndroidJUnit4::class)
class NavigationSwitcherViewTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val context = inst.targetContext

    private fun View.descendants(): Sequence<View> = sequence {
        yield(this@descendants)
        if (this@descendants is ViewGroup) {
            for (i in 0 until childCount) yieldAll(getChildAt(i).descendants())
        }
    }

    private fun View.sizeInDp(w: Int, h: Int) {
        fun px(dp: Int) = (dp * resources.displayMetrics.density).roundToInt()
        fun exact(dp: Int) = View.MeasureSpec.makeMeasureSpec(px(dp), View.MeasureSpec.EXACTLY)
        measure(exact(w), exact(h))
        layout(0, 0, measuredWidth, measuredHeight)
    }

    @Test fun landscapeStartsAtNewestAndOnlyPinnedRowsAcceptTaps() {
        inst.runOnMainSync {
            val choices = mutableListOf<SwitchTarget>()
            val panel = NavigationSwitcherView(context) { choices.add(it) }
            val cards = List(12) { NavigationRecents.Card("p$it", "App $it", ColorDrawable(), Intent()) }
            panel.showHistory(cards, true)
            panel.sizeInDp(640, 320)
            val scroll = panel.descendants().filterIsInstance<ScrollView>().single()
            val rows = panel.descendants().filter { it.tag is SwitchTarget.App }.toList()
            assertEquals(cards.reversed(), rows.map { (it.tag as SwitchTarget.App).card })
            assertTrue(scroll.height >= rows.last().height && rows.last().width > 0)
            assertTrue(scroll.canScrollVertically(-1))
            assertFalse(scroll.canScrollVertically(1))
            rows.last().performClick()
            assertTrue(choices.isEmpty())
            panel.pin()
            scroll.scrollTo(0, 0)
            assertTrue(scroll.canScrollVertically(1))
            rows.first().performClick()
            assertSame(cards.last(), (choices.single() as SwitchTarget.App).card)
        }
    }

    @Test fun deniedHistoryLeavesSystemActionsAndNoPreviouslyLoadedShortcuts() {
        inst.runOnMainSync {
            val choices = mutableListOf<SwitchTarget>()
            val panel = NavigationSwitcherView(context) { choices.add(it) }
            val cards = listOf(NavigationRecents.Card("p", "One", ColorDrawable(), Intent()))
            panel.showHistory(cards, true)
            panel.showHistory(cards, false)
            panel.pin()
            panel.sizeInDp(320, 640)
            assertFalse(panel.descendants().any { it.tag is SwitchTarget.App })
            assertTrue(panel.descendants().filterIsInstance<TextView>().any {
                it.text == AppLanguage.text(context,R.string.nav_switcher_no_access)
            })
            val overview = requireNotNull(panel.findViewWithTag<View>(SwitchTarget.Overview))
            assertTrue(overview.width > 0 && overview.height > 0)
            overview.performClick()
            assertSame(SwitchTarget.Overview, choices.single())
        }
    }
}
