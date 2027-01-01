// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.NavigationTasks
import com.dpsmpx.dplauncher.core.TaskAction
import com.dpsmpx.dplauncher.core.TaskCommand
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NavigationRootTasksTest {
    @Test fun noRootAccessByDefaultOrAfterCancellation() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val backend = NavigationRootTasks(ctx,{ false }) { error("Command without opt-in") }
        assertNull(backend.load())
        assertNull(NavigationSu.execute(TaskCommand.Recents,{ false }))
    }

    // The test transport uses the emulator shell, never a real root manager.
    @Test fun disposableFixtureSwitchRemoveAndStopAreObservedIndependently() {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("dpDisposable")=="true" && args.getString("dpCatalogFixture")=="true")
        assertTrue(Build.HARDWARE in listOf("ranchu","goldfish") || Build.FINGERPRINT.startsWith("generic"))
        val inst = InstrumentationRegistry.getInstrumentation()
        val ctx = inst.targetContext
        val automation = inst.uiAutomation
        val fixture = "com.dpsmpx.dplauncher.qacatalog"
        val launch = requireNotNull(ctx.packageManager.getLaunchIntentForPackage(fixture)?.component)
        assertEquals(fixture,launch.packageName)
        fun shell(cmd: String) = ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(cmd))
            .bufferedReader().use { it.readText() }
        var approvedId = -1
        val backend = NavigationRootTasks(ctx,{ true }) { cmd ->
            when (cmd) {
                is TaskCommand.Focus -> assertEquals(TaskCommand.Focus(approvedId).command,cmd.command)
                is TaskCommand.Remove -> assertEquals(TaskCommand.Remove(approvedId).command,cmd.command)
                is TaskCommand.Stop -> assertEquals(TaskCommand.Stop(0,fixture).command,cmd.command)
                else -> Unit
            }
            val output = shell(cmd.command)
            val summary = when (cmd) {
                TaskCommand.Recents -> {
                    val parsed = NavigationTasks.parse(output,0)
                    val entries = output.lines().count { it.startsWith("  * Recent #") }
                    "entries=$entries recognized=${parsed?.allIds?.size} fixture=${parsed?.tasks?.any { it.pkg == fixture }}"
                }
                TaskCommand.Stacks -> "containsFixture=${output.contains(fixture)}"
                TaskCommand.Foreground -> "fixtureResumed=${output.lines().any { it.contains("ResumedActivity") && it.contains(fixture) }}"
                TaskCommand.Uids -> "numeric=${output.trim().lines().drop(1).all { it.trim().toIntOrNull()!=null }}"
                else -> "empty=${output.isBlank()}"
            }
            android.util.Log.i("DPTaskQA","${cmd.javaClass.simpleName} $summary")
            output
        }
        fun startFixture(): NavigationTaskGroup {
            val result = shell("am start -W -n ${launch.flattenToString()}")
            assertTrue("Fixture did not launch",result.contains("Status: ok"))
            val groups = requireNotNull(backend.load()) { "Unsupported recents dump" }
            val group = requireNotNull(groups.singleOrNull { it.tasks.first().pkg == fixture }) { "Missing fixture in task list" }
            assertTrue("Fixture must be a non-system app",group.manageable)
            approvedId = group.tasks.first().id
            return group
        }
        try {
            shell("am force-stop $fixture")
            val group = startFixture()
            val task = group.tasks.first()
            assertFalse(backend.perform(task.copy(token="stale"),TaskAction.FOCUS))
            shell("input keyevent KEYCODE_HOME")
            SystemClock.sleep(600)
            assertFalse(NavigationTasks.focused(shell(TaskCommand.Foreground.command),task))
            assertTrue("Focus must restore the exact task",backend.perform(task,TaskAction.FOCUS))
            if (Build.VERSION.SDK_INT in 31..36) {
                assertTrue("Expected a single leaf root task",task.id in group.removable)
                assertTrue("The task must disappear from recents",backend.perform(task,TaskAction.REMOVE))
                assertFalse(backend.perform(task,TaskAction.FOCUS))
            } else assertTrue(group.removable.isEmpty())
            val latest = startFixture().tasks.first()
            assertTrue("Must observe both stopped flag and UID exit",backend.perform(latest,TaskAction.STOP))
        } finally {
            shell("am force-stop $fixture")
        }
    }
}
