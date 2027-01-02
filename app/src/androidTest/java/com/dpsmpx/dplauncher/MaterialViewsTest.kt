// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.util.Log
import android.view.ContextThemeWrapper
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ScrollView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.MaterialScheme
import com.dpsmpx.dplauncher.core.NavigationTask
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.Locale

/** Only render the supplied app View. No screen capture or user data. */
internal fun recordMaterialExample(view: View, name: String) {
    val args = InstrumentationRegistry.getArguments()
    if (args.getString("dpDisposable") != "true") return
    val output = args.getString("additionalTestOutputDir")?.takeIf { it.isNotBlank() } ?: return
    if (view.width <= 0 || view.height <= 0) return
    if (!File(output).isDirectory && !File(output).mkdirs()) return
    val bitmap = Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
    try {
        view.draw(Canvas(bitmap))
        File(output,"material-$name.png").outputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it))
        }
    } finally { bitmap.recycle() }
}

@RunWith(AndroidJUnit4::class)
class MaterialViewsTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private fun themed(day: Boolean, language: String, scale: Float): Context {
        val ctx = inst.targetContext
        val config = Configuration(ctx.resources.configuration).apply {
            fontScale = scale
            setLocale(Locale.forLanguageTag(language))
        }
        return ContextThemeWrapper(ctx.createConfigurationContext(config),
            if (day) R.style.AppThemeLight else R.style.AppTheme)
    }

    private fun View.render(material: DpMaterial, width: Int, height: Int) {
        fun exact(n: Int) = View.MeasureSpec.makeMeasureSpec(material.dp(n),View.MeasureSpec.EXACTLY)
        measure(exact(width),exact(height))
        layout(0,0,measuredWidth,measuredHeight)
    }

    private fun View.visibleViews(): Sequence<View> = sequence {
        if (visibility != View.VISIBLE) return@sequence
        yield(this@visibleViews)
        if (this@visibleViews is ViewGroup)
            for (i in 0 until childCount) yieldAll(getChildAt(i).visibleViews())
    }

    @Test fun statesAreIndependentAndBothPalettesHaveLegibleActions() {
        inst.runOnMainSync {
            for (day in listOf(true,false)) for (language in listOf("ru","en")) {
                val ctx = themed(day,language,2f)
                val m = DpMaterial(ctx,day)
                val ui = m.column().apply { setBackgroundColor(m.colors.surface) }
                val a = m.button(DpMaterial.Action.ROW)
                val b = m.button(DpMaterial.Action.ROW)
                a.setText(R.string.settings_data)
                b.setText(R.string.settings_workspace)
                ui.addView(a,m.fullWidth(4))
                ui.addView(b,m.fullWidth(4))
                val toggle = m.toggle().apply { setText(R.string.setup_auto_categories) }
                ui.addView(toggle,m.fullWidth(4))
                ui.render(m,320,640)
                assertEquals(language,ctx.getString(R.string.language_code))
                assertTrue(a.height >= m.dp(48) && b.height >= m.dp(48) && toggle.height >= m.dp(48))
                assertTrue(a.lineCount > 1)
                assertTrue(a.layout.getEllipsisCount(a.lineCount-1) == 0)
                assertNotSame(a.background,b.background)
                val idle = b.currentTextColor
                a.isSelected = true
                assertEquals(m.colors.onTonal,a.currentTextColor)
                assertEquals(idle,b.currentTextColor)
                a.isEnabled = false
                assertEquals(m.colors.secondaryText,a.currentTextColor)
                assertTrue(MaterialScheme.contrast(a.currentTextColor,m.colors.quiet) >= 4.5)
                toggle.performClick()
                assertTrue(toggle.isChecked)
                Log.i("DPMaterialQA","language=$language day=$day font=2 primary=${m.colors.primary} " +
                    "systemPalette=${m.colors != MaterialScheme.resolve(day)} height=${a.height}")
            }
        }
    }

    @Test fun pinnedPanelScrollsEveryActionAtDoubleFontScaleInBothOrientations() {
        inst.runOnMainSync {
            for ((width,height) in listOf(320 to 640,640 to 320)) {
                val ctx = themed(false,"ru",2f)
                val m = DpMaterial(ctx)
                val choices = mutableListOf<SwitchTarget>()
                val panel = NavigationSwitcherView(ctx) { choices.add(it) }
                val tasks = List(8) { i ->
                    val task = NavigationTask(0,i+1,"ab","qa.app$i/.Main",10201+i)
                    NavigationTaskGroup(ctx.getString(R.string.settings_data),ColorDrawable(m.colors.primary),
                        listOf(task),true,setOf(task.id))
                }
                panel.showTasks(tasks)
                panel.render(m,width,height)
                panel.findViewWithTag<Button>(SwitchTarget.Home).performClick()
                assertTrue(choices.isEmpty())
                panel.pin()
                panel.render(m,width,height)
                val scroll = panel.visibleViews().filterIsInstance<ScrollView>().single()
                assertTrue(scroll.height >= m.dp(48))
                assertTrue(scroll.canScrollVertically(-1))
                val buttons = scroll.visibleViews().filterIsInstance<Button>().toList()
                for (target in listOf(SwitchTarget.Home,SwitchTarget.Overview,SwitchTarget.Manager,
                    SwitchTarget.Windows,SwitchTarget.Cancel)) {
                    val button = buttons.single { it.tag == target }
                    assertTrue(button.text.toString(),button.width >= m.dp(48) && button.height >= m.dp(48))
                    assertTrue(button.layout.getEllipsisCount(button.lineCount-1)==0)
                }
                assertEquals(8,buttons.count { it.tag is SwitchTarget.Task })
                val newest = buttons.last { it.tag is SwitchTarget.Task }
                val bounds = Rect(0,0,newest.width,newest.height)
                scroll.offsetDescendantRectToMyCoords(newest,bounds)
                assertTrue("Newest row $bounds at ${scroll.scrollY} height ${scroll.height}",
                    bounds.top >= scroll.scrollY && bounds.bottom <= scroll.scrollY+scroll.height)
                assertTrue(newest.compoundDrawables.any { it != null })
                recordMaterialExample(panel,"pinned-${width}dp")
                scroll.scrollTo(0,0)
                assertTrue(scroll.canScrollVertically(1))
                buttons.first { it.tag is SwitchTarget.Task }.performClick()
                assertEquals(8,(choices.single() as SwitchTarget.Task).task.id)
            }
        }
    }
}
