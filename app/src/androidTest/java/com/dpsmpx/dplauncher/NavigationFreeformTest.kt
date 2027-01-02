// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.ComponentName
import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Build
import android.os.Process
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.MotionEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NavigationFreeformTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val pkg = "com.dpsmpx.dplauncher.qacatalog"
    private val component = "$pkg/.FreeformProbeActivity"
    private fun shell(command: String) = ParcelFileDescriptor.AutoCloseInputStream(
        inst.uiAutomation.executeShellCommand(command)).bufferedReader().use { it.readText() }

    private fun control(action: String) =
        shell("am broadcast --receiver-foreground -a qa.$action -n $component\$Control")

    private data class Probe(val id: Int, val instance: Int, val multi: Boolean, val focused: Boolean,
                             val taps: Int, val bounds: WindowBox)
    private fun observe(stage: String, check: (Probe) -> Boolean): Probe {
        val deadline = SystemClock.elapsedRealtime() + 7000
        do {
            val v = control("status").substringAfter("window=","").takeWhile { it.isLetterOrDigit() || it in ",-" }.split(',')
            if (v.size == 9) {
                val p = Probe(v[0].toInt(),v[1].toInt(),v[2].toBooleanStrict(),v[3].toBooleanStrict(),v[4].toInt(),
                    WindowBox(v[5].toInt(),v[6].toInt(),v[7].toInt(),v[8].toInt()))
                if (p.focused && check(p)) {
                    Log.i("DPWindowQA","$stage $p")
                    return p
                }
            }
            SystemClock.sleep(120)
        } while (SystemClock.elapsedRealtime() < deadline)
        error("Unexpected state at $stage ${control("status")}")
    }

    private fun tap(box: WindowBox) {
        val start = SystemClock.uptimeMillis()
        for (action in intArrayOf(MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(start,SystemClock.uptimeMillis(),action,
                (box.x + box.right)/2f,(box.y + box.bottom)/2f,0)
            event.source = InputDevice.SOURCE_TOUCHSCREEN
            try { assertTrue(inst.uiAutomation.injectInputEvent(event,true)) }
            finally { event.recycle() }
            SystemClock.sleep(50)
        }
    }

    @Test fun freeformRetainsTheSameTaskAndContent() {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("dpDisposable") == "true" && args.getString("dpCatalogFixture") == "true")
        assertTrue(Build.HARDWARE in listOf("ranchu","goldfish") || Build.FINGERPRINT.startsWith("generic"))
        val ctx = inst.targetContext
        val fake = TaskWindow(NavigationTask(0,1,"aa",component,10100),WindowBox(0,0,320,640),false,true)
        val denied = NavigationRootTasks(ctx,{ false }) { error("Root access disabled") }
        assertEquals(WindowResult.UNAVAILABLE,denied.performWindow(WindowRequest(fake,WindowMove.FLOAT)))
        if (args.getString("dpFreeform") != "true") return
        assertTrue(Build.VERSION.SDK_INT in 35..36)
        assertTrue(NavigationWindowActions.freeformSupported(ctx))
        assertNotNull(NavigationWindowActions.launchOptions(ctx))
        val screen = requireNotNull(NavigationWindowActions.screen(ctx))
        var allowed = true
        var mutations = 0
        var modes = 0
        var approved = -1
        val backend = NavigationRootTasks(ctx,{ allowed }) { command ->
            when (command) {
                TaskCommand.Stacks, TaskCommand.Recents, TaskCommand.Foreground -> Unit
                is TaskCommand.WindowMode -> {
                    assertTrue(approved > 0 && " --task $approved " in command.command)
                    assertTrue(command.command.endsWith(" -n $component"))
                    modes++
                    mutations++
                }
                is TaskCommand.Remove -> {
                    assertEquals(TaskCommand.Remove(approved).command,command.command)
                    mutations++
                }
                is TaskCommand.Resize -> {
                    assertTrue(approved > 0 && command.command.startsWith("/system/bin/am task resize $approved "))
                    mutations++
                }
                else -> error("Unexpected operation")
            }
            shell(command.command).also {
                if (command is TaskCommand.WindowMode || command is TaskCommand.Resize)
                    Log.i("DPWindowQA","${command.command} ${it.take(400)}")
            }
        }
        fun window(): TaskWindow {
            val group = backend.load()?.singleOrNull { it.tasks.first().pkg == pkg }
            return requireNotNull(group?.windows?.get(approved)) { "No controls for task $approved in $group" }
        }
        try {
            shell("am force-stop $pkg")
            assertTrue(control("enable").contains("configured"))
            val result = shell("am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n $component")
            assertTrue(result,result.contains("Status: ok"))
            val before = observe("before") { !it.multi && it.bounds == screen }
            approved = before.id
            var previous = window()
            val original = previous.task
            assertEquals(component,original.component)
            assertFalse(previous.floating)
            val stale = previous.copy(task=original.copy(token="stale"))
            assertEquals(WindowResult.UNAVAILABLE,backend.performWindow(WindowRequest(stale,WindowMove.FLOAT)))
            allowed = false
            assertEquals(WindowResult.UNAVAILABLE,backend.performWindow(WindowRequest(previous,WindowMove.FLOAT)))
            allowed = true
            assertEquals(0,mutations)
            tap(before.bounds)
            observe("input") { it.id == approved && it.taps == 1 }
            var taps = 1
            for (move in listOf(WindowMove.FLOAT,WindowMove.SMALL,WindowMove.BOTTOM_RIGHT,
                WindowMove.TOP_LEFT,WindowMove.LARGE,WindowMove.EXPAND)) {
                val request = WindowRequest(previous,move)
                assertEquals(move.name,WindowResult.VERIFIED,backend.performWindow(request))
                val current = window()
                assertEquals(original,current.task)
                assertTrue(request.confirmed(current,screen,NavigationFreeform.place(screen,move,previous.box)))
                val measured = observe(move.name) { it.id == approved && it.multi == (move != WindowMove.EXPAND) &&
                    it.bounds == current.box && it.taps == taps }
                assertEquals(before.instance,measured.instance)
                if (move == WindowMove.SMALL) {
                    tap(current.box)
                    taps++
                    observe("floating input") { it.id == approved && it.taps == taps }
                }
                previous = current
            }
            assertEquals(2,modes)
            assertTrue(mutations in 6..7)
            assertEquals(listOf(original),NavigationTasks.parse(shell(TaskCommand.Recents.command),0)
                ?.tasks?.filter { it.pkg == pkg })
            // Return to freeform, then close just this task. No force-stop
            // command is accepted by the transport.
            assertEquals(WindowResult.VERIFIED,backend.performWindow(WindowRequest(previous,WindowMove.FLOAT)))
            observe("return") { it.id == approved && it.multi && it.taps == taps }
            assertTrue(backend.perform(original,TaskAction.REMOVE))
            assertFalse(approved in requireNotNull(NavigationTasks.parse(shell(TaskCommand.Recents.command),0)).allIds)
            Log.i("DPWindowQA","closed task $approved")
            val foreground = inst.startActivitySync(Intent(ctx,NavigationProbeActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            try {
                inst.waitForIdleSync()
                // Same public API and options as the shortcut. No shell
                // launch, permission grant or privileged mode request.
                foreground.getSystemService(LauncherApps::class.java).startMainActivity(
                    requireNotNull(ComponentName.unflattenFromString(component)),Process.myUserHandle(),null,
                    requireNotNull(NavigationWindowActions.launchOptions(foreground)))
                val launched = observe("LauncherApps") { it.id != approved && it.taps == 0 }
                assertTrue(launched.bounds.inside(screen))
                assertEquals(launched.bounds != screen,launched.multi)
                assertEquals(3,modes)
                assertTrue(mutations in 8..10)
                approved = launched.id
                val name = requireNotNull(ComponentName.unflattenFromString(component))
                val uid = ctx.packageManager.getApplicationInfo(pkg,0).uid
                fun deadline() = SystemClock.elapsedRealtime() + 3500L
                val initial = mutations
                assertEquals(WindowResult.UNAVAILABLE,backend.afterShortcut(name,uid,0))
                assertEquals(WindowResult.UNAVAILABLE,backend.afterShortcut(name,uid + 1,deadline()))
                val lostFocus = NavigationRootTasks(ctx,{ true }) { command ->
                    when (command) {
                        TaskCommand.Stacks, TaskCommand.Recents -> shell(command.command)
                        TaskCommand.Foreground -> ""
                        else -> error("Lost focus must block the change")
                    }
                }
                assertEquals(WindowResult.UNAVAILABLE,lostFocus.afterShortcut(name,uid,deadline()))
                assertEquals(initial,mutations)
                assertEquals(WindowResult.VERIFIED,backend.afterShortcut(name,uid,deadline()))
                val floating = observe("shortcut with root") { it.id == approved && it.multi && it.bounds != screen }
                assertEquals(floating.bounds,window().box)
                assertEquals(if (launched.multi) 3 else 4,modes)
                val count = mutations
                assertEquals(WindowResult.VERIFIED,backend.afterShortcut(name,uid,deadline()))
                assertEquals(count,mutations)
                assertEquals(1,NavigationTasks.parse(shell(TaskCommand.Recents.command),0)
                    ?.tasks?.count { it.pkg == pkg })
            } finally {
                inst.runOnMainSync { foreground.finishAndRemoveTask() }
            }
        } catch (e: Throwable) {
            Log.i("DPWindowQA",control("status"))
            Log.i("DPWindowQA",shell(TaskCommand.Foreground.command).lines().filter {
                "ResumedActivity" in it
            }.joinToString("\n").take(1500))
            val info = ctx.packageManager.getActivityInfo(requireNotNull(ComponentName.unflattenFromString(component)),0)
            Log.i("DPWindowQA","manifest=${info.enabled} exported=${info.exported} doc=${info.documentLaunchMode}" +
                " target=${info.targetActivity} permission=${info.permission}")
            val snapshot = NavigationTasks.parse(shell(TaskCommand.Recents.command),0)
            Log.i("DPWindowQA","resizable=${snapshot?.resizable} launcher=${snapshot?.singleLauncher}")
            Log.i("DPWindowQA",shell(TaskCommand.Recents.command).lines().filter { pkg in it }.joinToString("\n").take(2800))
            Log.i("DPWindowQA",shell(TaskCommand.Stacks.command).split("RootTask id=").filter { pkg in it }
                .joinToString("\n").take(2800))
            throw e
        } finally {
            control("disable")
            shell("am force-stop $pkg")
        }
    }
}
