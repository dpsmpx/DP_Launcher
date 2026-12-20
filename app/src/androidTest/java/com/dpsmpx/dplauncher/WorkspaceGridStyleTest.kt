// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.ContextThemeWrapper
import android.widget.GridView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WorkspaceGridStyleTest {
    private fun compare(theme: Int) {
        val inst = InstrumentationRegistry.getInstrumentation()
        var outcome: Result<Unit>? = null
        inst.runOnMainSync {
            outcome = runCatching {
                val context = ContextThemeWrapper(inst.targetContext, theme)
                val reference = GridView(context).apply {
                    isVerticalScrollBarEnabled = false
                    setSelector(ColorDrawable(Color.TRANSPARENT))
                }
                val grid = newWorkspaceGrid(context)
                assertSame(context, grid.context)
                assertFalse(grid.isVerticalScrollBarEnabled)
                assertFalse(grid.isHorizontalScrollBarEnabled)
                assertEquals(Color.TRANSPARENT, (grid.selector as ColorDrawable).color)
                assertEquals(reference.isFocusable, grid.isFocusable)
                assertEquals(reference.isFocusableInTouchMode, grid.isFocusableInTouchMode)
                assertEquals(reference.descendantFocusability, grid.descendantFocusability)
                assertEquals(reference.importantForAccessibility, grid.importantForAccessibility)
                assertEquals(reference.accessibilityClassName, grid.accessibilityClassName)
                assertEquals(reference.overScrollMode, grid.overScrollMode)
                assertEquals(reference.isScrollContainer, grid.isScrollContainer)
                assertEquals(reference.choiceMode, grid.choiceMode)
                assertEquals(reference.paddingTop, grid.paddingTop)
                assertEquals(reference.paddingBottom, grid.paddingBottom)
                assertEquals(reference.paddingStart, grid.paddingStart)
                assertEquals(reference.paddingEnd, grid.paddingEnd)
            }
        }
        requireNotNull(outcome).getOrThrow()
    }

    @Test fun darkGridRetainsPlatformBehavior() = compare(R.style.AppTheme)
    @Test fun lightGridRetainsPlatformBehavior() = compare(R.style.AppThemeLight)
}
