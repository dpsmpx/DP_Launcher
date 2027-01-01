// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.KeyguardManager
import android.app.UiAutomation
import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.MotionEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.NavAction
import com.dpsmpx.dplauncher.core.NavEdge
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Real Home gesture, Android PiP window and decoder in a separate, disposable test APK. */
@RunWith(AndroidJUnit4::class)
class PipNavigationTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val context = inst.targetContext
    private lateinit var automation: UiAutomation
    private val pkg = "com.dpsmpx.dplauncher.qacatalog"
    private val activity = "$pkg/.PipProbeActivity"

    private fun shell(command: String) = ParcelFileDescriptor.AutoCloseInputStream(
        automation.executeShellCommand(command)).bufferedReader().use { it.readText().trim() }

    private fun <T> main(block: () -> T): T {
        val task = java.util.concurrent.FutureTask { block() }
        inst.runOnMainSync(task)
        return task.get()
    }

    private fun waitFor(message: String, condition: () -> Boolean) {
        val until = SystemClock.uptimeMillis() + 15_000
        do {
            if (condition()) return
            SystemClock.sleep(120)
        } while (SystemClock.uptimeMillis() < until)
        fail(message)
    }

    private data class Video(val identity: List<String>, val focused: Boolean, val pip: Boolean,
                             val playing: Boolean, val position: Int, val frames: Int,
                             val hints: Int, val entries: Int)

    private fun query(action: String = "status"): Video? {
        // UiAutomation executes directly, so the nested class name needs no shell quoting.
        val response = shell("am broadcast --receiver-foreground -a qa.$action -n $activity\$Control")
        val v = response.substringAfter("video=","").takeWhile { it.isLetterOrDigit() || it == ',' }.split(',')
        if (v.size != 10) return null
        return Video(v.take(3),v[3].toBooleanStrict(),v[4].toBooleanStrict(),v[5].toBooleanStrict(),
            v[6].toInt(),v[7].toInt(),v[8].toInt(),v[9].toInt())
    }

    private fun video(stage: String, check: (Video) -> Boolean): Video {
        var latest: Video? = null
        try {
            waitFor(stage) {
                latest = query()
                latest?.let(check) == true
            }
        } finally {
            Log.i("DPPipQA","$stage $latest")
        }
        return requireNotNull(latest)
    }

    private fun open(): Video {
        val result = shell("am start -W -n $activity")
        assertFalse(result,result.contains("Error:"))
        return video("fullscreen") { it.focused && !it.pip && it.playing && it.frames >= 2 }
    }

    private fun swipe(distance: Int, duration: Long, cancel: Boolean = false) {
        waitFor("DP bottom strip missing") { main { NavigationGestureService.currentGeometryReady() } }
        val zone = main { NavigationGestureService.currentZoneBounds().getValue(NavEdge.BOTTOM) }
        val start = SystemClock.uptimeMillis() - duration
        fun send(action: Int, time: Long, dp: Int) {
            val y = zone.bottom - 2f - dp * context.resources.displayMetrics.density
            val e = MotionEvent.obtain(start,start + time,action,zone.exactCenterX(),y,0)
            e.source = InputDevice.SOURCE_TOUCHSCREEN
            try { assertTrue("Touch injection failed",automation.injectInputEvent(e,true)) }
            finally { e.recycle() }
        }
        // Fixed sensor times make velocity independent of emulator load and binder latency.
        send(MotionEvent.ACTION_DOWN,0,0)
        send(MotionEvent.ACTION_MOVE,duration / 2,distance / 2)
        // Cross the normal HOME threshold at release, avoiding a synthetic
        // stationary hold while the emulator waits on synchronous injection.
        send(MotionEvent.ACTION_MOVE,duration - 8,if (cancel) distance else minOf(90,distance))
        send(if (cancel) MotionEvent.ACTION_CANCEL else MotionEvent.ACTION_UP,duration,distance)
    }

    private fun sequence() = main { NavigationGestureService.actionSequence }

    private fun checkHome(before: Long) {
        assertEquals(before+1,sequence())
        assertEquals(NavAction.HOME,main { NavigationGestureService.lastAction })
        assertTrue("System refused HOME",main { NavigationGestureService.lastActionAccepted })
    }

    private fun prepareHome(original: String): String {
        // Installing another HOME can invalidate the AVD default and cause a
        // translucent resolver to cover the player instead of a real desktop.
        val expected = requireNotNull(ComponentName.unflattenFromString(original))
        require(expected.packageName != "android" && expected.packageName != context.packageName)
        val intent = "-a android.intent.action.MAIN -c android.intent.category.HOME"
        fun resolve() = ComponentName.unflattenFromString(shell("cmd package resolve-activity --components $intent"))
        if (resolve() != expected) {
            require(shell("cmd package query-activities --components $intent").lines()
                .any { ComponentName.unflattenFromString(it) == expected })
            val result = shell("cmd package set-home-activity ${expected.flattenToString()}")
            assertTrue(result,result.contains("Success"))
            waitFor("Could not restore pre-install HOME") { resolve() == expected }
        }
        return expected.packageName
    }

    private fun awaitDesktop(home: String) {
        waitFor("Expected the AVD desktop in front, not the HOME chooser") {
            shell("dumpsys activity activities").lineSequence().any { line ->
                (line.contains("mResumedActivity:") || line.contains("topResumedActivity=") ||
                    line.contains("ResumedActivity:")) && line.contains(" $home/")
            }
        }
        Log.i("DPPipQA","AVD desktop resumed")
    }

    private fun runVideo(home: String) {
        shell("am force-stop $pkg")
        shell("appops set $pkg PICTURE_IN_PICTURE allow")
        val first = open()
        val before = sequence()
        val touches = main { NavigationGestureService.touchDownSequence }
        swipe(120,90,cancel=true)
        swipe(72,200)
        assertEquals(touches+2,main { NavigationGestureService.touchDownSequence })
        assertEquals(before,sequence())
        assertTrue(requireNotNull(query()).focused)

        swipe(72,90)
        checkHome(before)
        val pip = video("gesture HOME") { it.pip && it.playing && it.entries == 1 }
        if (Build.VERSION.SDK_INT < 31) assertTrue(pip.hints > 0)
        assertEquals(first.identity,pip.identity)
        awaitDesktop(home)
        video("rendering in PiP") { it.pip && it.frames > pip.frames && it.position != pip.position }
        // Exercise the same receiver as the PiP RemoteAction without clicking system UI.
        query("toggle")
        video("paused") { it.pip && !it.playing }
        query("toggle")
        val resumed = video("resumed") { it.pip && it.playing }
        val fullscreen = open()
        assertEquals(first.identity,fullscreen.identity)
        video("returned") { it.focused && it.frames > resumed.frames && it.position != resumed.position }
        checkHome(before)

        // Control experiment only. An explicit HOME intent may behave differently by OS.
        shell("am start -W -a android.intent.action.MAIN -c android.intent.category.HOME")
        video("HOME intent") { !it.focused }
        SystemClock.sleep(800)
        Log.i("DPPipQA","HOME intent settled ${query()}")
        shell("am force-stop $pkg")
        shell("appops set $pkg PICTURE_IN_PICTURE ignore")
        val denied = open()
        val next = sequence()
        swipe(120,200)
        checkHome(next)
        awaitDesktop(home)
        video("permission revoked") { !it.focused && !it.pip && !it.playing }
        val stopped = requireNotNull(query())
        assertEquals(denied.identity,stopped.identity)
        assertEquals(0,stopped.entries)
        checkHome(next)
    }

    @Test fun homeAndVideoContinuity() {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("dpDisposable") == "true" && args.getString("dpCatalogFixture") == "true")
        assertTrue("Disposable emulator required",Build.HARDWARE in listOf("ranchu","goldfish") ||
            Build.FINGERPRINT.startsWith("generic"))
        val lock = context.getSystemService(KeyguardManager::class.java)
        assertFalse(lock.isDeviceSecure || lock.isKeyguardLocked)
        assertTrue("PiP-capable AVD required",context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE))
        automation = inst.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
        fun get(key: String) = shell("settings --user current get secure $key")
        fun set(key: String, value: String) {
            if (value.isEmpty() || value == "null") shell("settings --user current delete secure $key")
            else {
                require(value.matches(Regex("[A-Za-z0-9_.$/:+-]+")))
                shell("settings --user current put secure $key $value")
            }
        }
        val services = get("enabled_accessibility_services")
        val enabled = get("accessibility_enabled")
        val component = ComponentName(context,NavigationGestureService::class.java)
        val original = services.split(':').filter { ComponentName.unflattenFromString(it) != null }
        val bound = original.any { ComponentName.unflattenFromString(it) == component }
        val prefs = NavigationPrefs.prefs(context)
        val snapshot = prefs.all
        val keys = listOf("enabled","bottomMode","quickHome","homeDistance","recentsDistance","tapThrough")
        val mode = Regex("PICTURE_IN_PICTURE: (allow|deny|ignore|default)")
            .find(shell("appops get $pkg PICTURE_IN_PICTURE"))?.groupValues?.get(1) ?: "default"
        try {
            main {
                prefs.edit().putBoolean("enabled",true).putString("bottomMode","SWITCHER")
                    .putBoolean("quickHome",true).putInt("homeDistance",100).putInt("recentsDistance",100)
                    .putBoolean("tapThrough",false).apply()
            }
            if (!bound) set("enabled_accessibility_services",(original+component.flattenToString()).joinToString(":"))
            if (enabled != "1") set("accessibility_enabled","1")
            waitFor("DP service unavailable") { main { NavigationGestureService.currentGeometryReady() } }
            val split = main { NavigationGestureService.splitAdvertised() }
            Log.i("DPPipQA","API=${Build.VERSION.SDK_INT} nav=${NavigationSystemMode.read(context)} splitAdvertised=$split")
            runVideo(prepareHome(requireNotNull(args.getString("dpFixtureHome"))))
        } finally {
            try {
                shell("am force-stop $pkg")
                shell("appops set $pkg PICTURE_IN_PICTURE $mode")
            } finally {
                main {
                    val edit = prefs.edit()
                    for (key in keys) when (val value = snapshot[key]) {
                        is Boolean -> edit.putBoolean(key,value)
                        is Int -> edit.putInt(key,value)
                        is String -> edit.putString(key,value)
                        null -> edit.remove(key)
                    }
                    edit.apply()
                }
                if (!bound) set("enabled_accessibility_services",services)
                if (enabled != "1") set("accessibility_enabled",enabled)
                if (!bound) waitFor("DP still bound") { main { !NavigationGestureService.connected } }
            }
        }
    }
}
