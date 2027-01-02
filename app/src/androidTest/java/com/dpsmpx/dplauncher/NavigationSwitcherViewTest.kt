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
import com.dpsmpx.dplauncher.core.NavigationTask
import com.dpsmpx.dplauncher.core.TaskAction
import com.dpsmpx.dplauncher.core.BatchResult
import com.dpsmpx.dplauncher.core.ProcessSample
import com.dpsmpx.dplauncher.core.ServiceSample
import com.dpsmpx.dplauncher.core.TaskWindow
import com.dpsmpx.dplauncher.core.WindowBox
import com.dpsmpx.dplauncher.core.WindowMove
import com.dpsmpx.dplauncher.core.WindowRequest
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
            panel.sizeInDp(640,320)
            scroll.scrollTo(0,0)
            assertTrue(scroll.canScrollVertically(1))
            panel.descendants().first { it.tag is SwitchTarget.App }.performClick()
            assertSame(cards.last(), (choices.single() as SwitchTarget.App).card)
        }
    }

    @Test fun windowCommandsRequireAPinnedPanelAndAnAdvertisedAction() {
        inst.runOnMainSync {
            val choices = mutableListOf<SwitchTarget>()
            val panel = NavigationSwitcherView(context) { choices.add(it) }
            panel.showHistory(emptyList(),false)
            fun find(target: SwitchTarget) = panel.descendants().singleOrNull { it.tag === target }
            val windows = requireNotNull(find(SwitchTarget.Windows))
            assertEquals(View.GONE,windows.visibility)
            windows.performClick()
            panel.showWindows(true)
            assertNull(find(SwitchTarget.ToggleSplit))
            assertTrue(choices.isEmpty())

            panel.pin()
            panel.sizeInDp(320,480)
            assertEquals(View.VISIBLE,windows.visibility)
            windows.performClick()
            assertSame(SwitchTarget.Windows,choices.single())
            panel.showWindows(false)
            assertNull(find(SwitchTarget.ToggleSplit))
            assertEquals(View.VISIBLE,requireNotNull(find(SwitchTarget.Overview)).visibility)
            panel.descendants().filterIsInstance<TextView>().single {
                it.text == AppLanguage.text(context,R.string.nav_tasks_back)
            }.performClick()
            assertEquals(View.VISIBLE,windows.visibility)
            panel.showWindows(true)
            panel.sizeInDp(640,320)
            requireNotNull(find(SwitchTarget.ToggleSplit)).performClick()
            assertEquals(listOf(SwitchTarget.Windows,SwitchTarget.ToggleSplit),choices)
        }
    }

    @Test fun splitPickerConfirmsBothTaskIdentitiesAndSupportsBack() {
        inst.runOnMainSync {
            val choices = mutableListOf<SwitchTarget>()
            val panel = NavigationSwitcherView(context) { choices.add(it) }
            val first = NavigationTask(0,42,"aa","sample.app/.Doc",10122)
            val second = first.copy(id=43,token="ab")
            val labels = mapOf(first to "Sample",second to "Sample")
            val pair = com.dpsmpx.dplauncher.core.SplitPair(first,second)
            fun button(id: Int, vararg args: Any) = panel.descendants().filterIsInstance<TextView>().single {
                it.text == AppLanguage.text(context,id,*args)
            }
            panel.showTasks(emptyList())
            panel.showWindows(false,SplitOptions(labels,null))
            assertTrue(panel.descendants().none { it.tag is SwitchTarget.Split })
            panel.pin()
            panel.showWindows(false,SplitOptions(labels,null))
            panel.sizeInDp(320,480)
            button(R.string.nav_split_pair).performClick()
            button(R.string.nav_split_task,"Sample",42).performClick()
            button(R.string.nav_split_task,"Sample",43).performClick()
            button(R.string.nav_tasks_back).performClick()
            assertTrue(choices.isEmpty())
            button(R.string.nav_split_task,"Sample",43).performClick()
            button(R.string.nav_split_start).performClick()
            assertEquals(pair,(choices.single() as SwitchTarget.Split).request.pair)
            panel.showWindows(false,SplitOptions(labels,pair))
            panel.sizeInDp(640,320)
            assertEquals(3,panel.descendants().count { it.tag is SwitchTarget.Split })
            button(R.string.nav_split_swap).performClick()
            assertEquals(com.dpsmpx.dplauncher.core.SplitAction.SWAP,
                (choices.last() as SwitchTarget.Split).request.action)
        }
    }

    @Test fun pinnedTaskOffersOnlyMovesForItsWindowState() {
        inst.runOnMainSync {
            val task = NavigationTask(0,42,"ab","sample.app/.Main",10122)
            val window = TaskWindow(task,WindowBox(30,60,280,500),true,true)
            val choices = mutableListOf<SwitchTarget>()
            fun open(w: TaskWindow): List<View> {
                val panel = NavigationSwitcherView(context) { choices.add(it) }
                panel.showTasks(listOf(NavigationTaskGroup("Sample",ColorDrawable(),listOf(task),true,
                    setOf(42),mapOf(task.id to w))))
                panel.pin()
                fun click(text: String) = panel.descendants().filterIsInstance<TextView>().single {
                    it.text == text
                }.performClick()
                click(AppLanguage.text(context,R.string.nav_tasks_more))
                click(AppLanguage.text(context,R.string.nav_float_controls,task.id))
                panel.sizeInDp(320,480)
                return panel.descendants().filter { it.tag is SwitchTarget.Reframe }.toList()
            }
            fun moves(views: List<View>) = views.map { (it.tag as SwitchTarget.Reframe).request.move }.toSet()
            assertEquals(setOf(WindowMove.EXPAND),moves(open(window.copy(visible=false))))
            assertEquals(WindowMove.values().toSet()-WindowMove.FLOAT,moves(open(window)))
            val full = window.copy(floating=false)
            val enter = open(full).single()
            assertTrue(choices.isEmpty())
            assertTrue(enter.filterTouchesWhenObscured)
            enter.performClick()
            assertEquals(WindowRequest(full,WindowMove.FLOAT),(choices.single() as SwitchTarget.Reframe).request)
        }
    }

    @Test fun groupedTasksRequirePinDetailsAndExplicitConfirmationToStop() {
        inst.runOnMainSync {
            val choices = mutableListOf<SwitchTarget>()
            val panel = NavigationSwitcherView(context) { choices.add(it) }
            val task = NavigationTask(0,42,"ab","sample.app/.Main",10122)
            val group = NavigationTaskGroup("Sample",ColorDrawable(),listOf(task,task.copy(id=43)),true,setOf(42))
            panel.showTasks(listOf(group))
            panel.sizeInDp(320,640)
            val single = panel.descendants().single { it.tag is SwitchTarget.Task }
            single.performClick()
            assertTrue(choices.isEmpty())
            fun button(id: Int) = panel.descendants().filterIsInstance<TextView>().single {
                it.text == AppLanguage.text(context,id)
            }
            panel.pin()
            button(R.string.nav_tasks_more).performClick()
            assertEquals(2,panel.descendants().count { it.tag is SwitchTarget.Task })
            button(R.string.nav_tasks_stop).performClick()
            assertTrue(choices.isEmpty())
            button(R.string.nav_tasks_back).performClick()
            assertTrue(choices.isEmpty())
            button(R.string.nav_tasks_stop).performClick()
            button(R.string.nav_tasks_confirm).performClick()
            val selection = choices.single() as SwitchTarget.Task
            assertEquals(TaskAction.STOP,selection.action)
            assertSame(task,selection.task)
        }
    }

    @Test fun managerShowsSeparateMetricsAndRequiresConfirmationForEligibleTasksOnly() {
        inst.runOnMainSync {
            val choices = mutableListOf<SwitchTarget>()
            val panel = NavigationSwitcherView(context) { choices.add(it) }
            val task = NavigationTask(0,42,"ab","sample.app/.Main",10122)
            val group = NavigationTaskGroup("Sample",ColorDrawable(),listOf(task,task.copy(id=43)),true,setOf(42))
            val protected = group.copy(manageable=false)
            assertTrue(listOf(protected).removalPlan().isEmpty())
            panel.showTasks(listOf(group))
            val manager = requireNotNull(panel.findViewWithTag<View>(SwitchTarget.Manager))
            assertEquals(View.GONE,manager.visibility)
            manager.performClick()
            assertTrue(choices.isEmpty())
            panel.pin()
            assertEquals(View.VISIBLE,manager.visibility)
            manager.performClick()
            assertSame(SwitchTarget.Manager,choices.single())
            val app = ManagedApp(group.label,task.pkg,group,listOf(ProcessSample(task.uid,55,4096,"00:01:02")),
                listOf(ServiceSample(task.pkg,".Worker",55,false)))
            val snapshot = ManagerSnapshot(1200,4000,listOf(app),true,true)
            panel.showManager(snapshot)
            panel.sizeInDp(640,320)
            fun button(id: Int,vararg args: Any) = panel.descendants().filterIsInstance<TextView>().single {
                it.text == AppLanguage.text(context,id,*args)
            }
            assertTrue(panel.descendants().filterIsInstance<TextView>().any {
                it.text.contains("00:01:02") && it.text.contains(".Worker")
            })
            button(R.string.nav_manager_all,1).performClick()
            button(R.string.nav_tasks_back).performClick()
            assertEquals(1,choices.size)
            button(R.string.nav_manager_all,1).performClick()
            button(R.string.nav_tasks_confirm).performClick()
            assertEquals(listOf(task),(choices.last() as SwitchTarget.CloseAll).tasks)
            panel.startBatch(1)
            button(R.string.nav_manager_cancel).performClick()
            assertSame(SwitchTarget.CancelBatch,choices.last())
            panel.batchFinished(BatchResult(emptyList(),emptyList(),listOf(task)))
            assertNotNull(button(R.string.nav_manager_result,0,0,1))
            assertFalse(panel.descendants().any { it.tag is SwitchTarget.CloseAll })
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
