// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.graphics.Rect
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.MotionEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.NavigationSplit
import com.dpsmpx.dplauncher.core.NavigationTasks
import com.dpsmpx.dplauncher.core.SplitAction
import com.dpsmpx.dplauncher.core.SplitPair
import com.dpsmpx.dplauncher.core.SplitRequest
import com.dpsmpx.dplauncher.core.WindowResult
import com.dpsmpx.dplauncher.core.TaskAction
import com.dpsmpx.dplauncher.core.TaskCommand
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NavigationSplitTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val pkg = "com.dpsmpx.dplauncher.qacatalog"
    private val component = "$pkg/.SplitProbeActivity"

    private fun shell(command: String) = ParcelFileDescriptor.AutoCloseInputStream(
        inst.uiAutomation.executeShellCommand(command)).bufferedReader().use { it.readText() }

    private data class Document(val id: Int, val multi: Boolean, val focus: Boolean, val taps: Int, val box: Rect)
    private fun documents(): List<Document> {
        val response = shell("am broadcast --receiver-foreground -a qa.windows -n $component\$State")
        return response.substringAfter("documents=","").takeWhile { it.isLetterOrDigit() || it in ",;-" }
            .split(';').mapNotNull { item ->
                val v = item.split(',')
                if (v.size != 8) return@mapNotNull null
                Document(v[0].toInt(),v[1].toBooleanStrict(),v[2].toBooleanStrict(),v[3].toInt(),
                    Rect(v[4].toInt(),v[5].toInt(),v[6].toInt(),v[7].toInt()))
            }
    }

    private fun observe(stage: String, check: (Document,Document) -> Boolean): List<Document> {
        val until = SystemClock.elapsedRealtime() + 7000
        do {
            val docs = documents()
            if (docs.size == 2 && check(docs[0],docs[1])) {
                Log.i("DPSplitQA","$stage $docs")
                return docs
            }
            SystemClock.sleep(120)
        } while (SystemClock.elapsedRealtime() < until)
        error("Unexpected state at $stage ${documents()}")
    }

    private fun tap(box: Rect) {
        val start = SystemClock.uptimeMillis()
        for (action in intArrayOf(MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(start,SystemClock.uptimeMillis(),action,box.exactCenterX(),box.exactCenterY(),0)
            event.source = InputDevice.SOURCE_TOUCHSCREEN
            try { assertTrue(inst.uiAutomation.injectInputEvent(event,true)) }
            finally { event.recycle() }
            SystemClock.sleep(50)
        }
    }

    @Test fun existingDocumentsEnterSwapAndExitWithoutDataLoss() {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("dpDisposable") == "true" && args.getString("dpCatalogFixture") == "true")
        assertTrue(Build.HARDWARE in listOf("ranchu","goldfish") || Build.FINGERPRINT.startsWith("generic"))
        val ctx = inst.targetContext
        if (Build.VERSION.SDK_INT !in 35..36) {
            assertNull(NavigationRootTasks(ctx,{ true }) { error("Unexpected command") }.splitOptions())
            return
        }
        // Only this disposable emulator uses the shell as a transport. Both
        // task IDs must belong to activities in the separate test APK.
        val approved = mutableSetOf<Int>()
        var mutations = 0
        var allowed = true
        val backend = NavigationRootTasks(ctx,{ allowed }) { command ->
            when (command) {
                TaskCommand.Stacks, TaskCommand.Foreground, TaskCommand.Recents, TaskCommand.WindowHelp -> Unit
                else -> {
                    assertEquals(2,approved.size)
                    assertTrue(command === TaskCommand.SwapSplit || approved.any { id ->
                        command.command in listOf(TaskCommand.Focus(id).command,TaskCommand.Split(id).command,
                            TaskCommand.ExitSplit(id).command)
                    })
                    mutations++
                }
            }
            shell(command.command)
        }
        try {
            shell("am force-stop $pkg")
            for (name in listOf(component,"$component\$Second")) {
                val result = shell("am start -W -n $name")
                assertTrue(result,result.contains("Status: ok"))
            }
            val docs = observe("before") { a,b -> a.id != b.id && !a.multi && !b.multi && b.focus }
            approved.addAll(docs.map { it.id })
            val options = requireNotNull(backend.splitOptions()) { "No split command set" }
            val tasks = options.labels.keys.filter { it.pkg == pkg }
            val pair = SplitPair(tasks.single { it.id == docs[0].id },tasks.single { it.id == docs[1].id })
            val enter = SplitRequest(pair,SplitAction.ENTER)
            allowed = false
            assertEquals(WindowResult.UNAVAILABLE,backend.performSplit(enter))
            allowed = true
            val stale = pair.copy(second=pair.second.copy(token="0"))
            assertEquals(WindowResult.UNAVAILABLE,backend.performSplit(enter.copy(pair=stale)))
            assertEquals(0,mutations)
            assertEquals(WindowResult.VERIFIED,backend.performSplit(enter))
            val shown = observe("split") { a,b -> a.multi && b.multi &&
                (a.box.bottom <= b.box.top || a.box.right <= b.box.left) }
            assertEquals(docs.map { it.id },shown.map { it.id })
            SystemClock.sleep(700) // finish the WM transition before testing touch delivery
            tap(shown[0].box)
            observe("first focused") { a,b -> a.focus && a.taps == 1 && !b.focus }
            tap(shown[1].box)
            observe("second focused") { a,b -> !a.focus && b.focus && b.taps == 1 }
            assertEquals(pair,backend.splitOptions()?.active)
            assertEquals(WindowResult.VERIFIED,backend.performSplit(SplitRequest(pair,SplitAction.SWAP)))
            observe("swapped") { a,b -> a.multi && b.multi &&
                (b.box.bottom <= a.box.top || b.box.right <= a.box.left) }
            SystemClock.sleep(600)
            assertEquals(WindowResult.UNAVAILABLE,backend.performSplit(SplitRequest(pair,SplitAction.EXPAND_FIRST)))
            val exit = SplitRequest(pair.reversed(),SplitAction.EXPAND_SECOND)
            assertEquals(WindowResult.VERIFIED,backend.performSplit(exit))
            val after = observe("restored first") { a,b ->
                !a.multi && a.focus && a.box == docs[0].box && a.taps == 1 && b.taps == 1
            }
            assertEquals(docs.map { it.id },after.map { it.id })
            assertEquals(4,mutations)
            // A stopped activity can retain its previous Configuration until it
            // resumes. Focus the original second task and inspect its live window.
            assertTrue(backend.perform(pair.second,TaskAction.FOCUS))
            val restored = observe("restored second") { a,b ->
                !a.multi && !b.multi && b.focus && b.box == docs[1].box && a.taps == 1 && b.taps == 1
            }
            assertEquals(docs.map { it.id },restored.map { it.id })
            val current = requireNotNull(NavigationTasks.parse(shell(TaskCommand.Recents.command),0))
            // The same fixture APK also hosts the PiP probe and catalog aliases.
            // Android can retain their recents entries after force-stop. Count
            // every instance of either document, including any unexpected new ID.
            val components = setOf(pair.first.component,pair.second.component)
            assertEquals(2,components.size)
            val documents = current.tasks.filter { it.component in components }
            assertEquals(setOf(pair.first,pair.second),documents.toSet())
            assertEquals(5,mutations)
        } catch (failure: Throwable) {
            val help = shell(TaskCommand.WindowHelp.command)
            val recent = shell(TaskCommand.Recents.command)
            val stacks = shell(TaskCommand.Stacks.command)
            val snapshot = NavigationTasks.parse(recent,0)
            val layout = snapshot?.let { NavigationSplit.layout(stacks,it,0) }
            Log.e("DPSplitQA","commands=${NavigationSplit.supported(help,Build.VERSION.SDK_INT)} " +
                "fixtureResizable=${snapshot?.resizable?.intersect(approved)} active=${layout?.active?.first?.id} " +
                "available=${layout?.available?.map { it.id }} mutations=$mutations windows=${documents()}")
            for (line in help.lines().filter { it.contains("split",true) || it.contains("moveToSideStage") }.take(12))
                Log.i("DPSplitQA",line.take(150))
            for (line in stacks.lines().filter { it.startsWith("RootTask id=") || it.contains(pkg) ||
                it.startsWith(" configuration=") }.take(54))
                Log.i("DPSplitQA",if (line.startsWith(" configuration="))
                    line.substringAfter("mWindowingMode=").take(90) else line.take(170))
            throw failure
        } finally {
            shell("am force-stop $pkg")
        }
    }
}
