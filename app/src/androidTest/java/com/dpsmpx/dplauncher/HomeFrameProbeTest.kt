// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class HomeFrameProbeTest {
    @Test fun oneWindowDrawAndCancellationDoNotDependOnHardwareCallbacks() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("dpDisposable") == "true")
        val inst = InstrumentationRegistry.getInstrumentation()
        HomeGestureTest().exercise(false) { home ->
            val messages = mutableListOf<String>()
            val rejected = mutableListOf<String>()
            val signal = CountDownLatch(1)
            val ui = Handler(Looper.getMainLooper())
            val probes = mutableListOf<HomeFrameProbe>()
            try {
                inst.runOnMainSync {
                    val decor = home.window.decorView
                    val created = SystemClock.elapsedRealtime()
                    fun probe(allowed: Boolean, record: (String) -> Unit) =
                        HomeFrameProbe(home.window, decor, ui, created, record, home.folderArtwork) { allowed }
                            .also { probes.add(it) }
                    val live = probe(true) {
                        messages.add(it)
                        if (it.startsWith("home_draw_v1 ")) signal.countDown()
                    }
                    val closed = probe(true) { rejected.add(it) }
                    val obsolete = probe(false) { rejected.add(it) }
                    val observer = decor.viewTreeObserver
                    observer.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
                        override fun onPreDraw(): Boolean {
                            observer.removeOnPreDrawListener(this)
                            val pre = System.nanoTime()
                            val ready = SystemClock.elapsedRealtime() - created
                            live.ready(ready, pre)
                            live.ready(ready, pre)
                            closed.ready(ready, pre)
                            closed.close()
                            obsolete.ready(ready, pre)
                            return true
                        }
                    })
                    decor.invalidate()
                }
                assertTrue("No draw observed on live window", signal.await(10, TimeUnit.SECONDS))
                inst.runOnMainSync { home.window.decorView.invalidate() }
                inst.waitForIdleSync()
                inst.runOnMainSync {
                    assertEquals(1, messages.count { it.startsWith("home_draw_v1 ") })
                    val frame = messages.single { it.startsWith("home_draw_v1 ") }.substringBefore(" pre_ns=")
                    val folders = messages.single { it.startsWith("home_folders_v1 ") }.substringBefore(" builds=")
                    assertEquals(frame.replace("home_draw_v1", "home_folders_v1"), folders)
                    assertNull(home.folderArtwork.endFrame())
                    assertTrue(messages.count { it.startsWith("home_frame_v1 ") } <= 1)
                    assertTrue(messages.count { it.startsWith("home_commit_v1 ") } <= 1)
                    assertTrue(rejected.isEmpty())
                }
            } finally {
                inst.runOnMainSync { probes.forEach { it.close() } }
            }
        }
    }

    @Test fun preDrawAfterFirstAttachmentUsesLiveWindow() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("dpDisposable") == "true")
        val inst = InstrumentationRegistry.getInstrumentation()
        HomeGestureTest().exercise(false) { home ->
            val signal = CountDownLatch(1)
            var probe: HomeFrameProbe? = null
            var child: View? = null
            try {
                inst.runOnMainSync {
                    val content = home.findViewById<ViewGroup>(android.R.id.content)
                    val root = View(home)
                    child = root
                    val detached = root.viewTreeObserver
                    val created = SystemClock.elapsedRealtime()
                    val live = HomeFrameProbe(home.window, root, Handler(Looper.getMainLooper()), created,
                        { if (it.startsWith("home_draw_v1 ")) signal.countDown() }) { root.parent === content }
                    probe = live
                    detached.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
                        override fun onPreDraw(): Boolean {
                            root.viewTreeObserver.removeOnPreDrawListener(this)
                            live.ready(SystemClock.elapsedRealtime() - created, System.nanoTime())
                            return true
                        }
                    })
                    assertFalse(root.isAttachedToWindow)
                    content.addView(root, 1, 1)
                    assertTrue(root.isAttachedToWindow)
                    assertNotSame(detached, root.viewTreeObserver)
                }
                assertTrue("Missing draw after first attach", signal.await(10, TimeUnit.SECONDS))
            } finally {
                inst.runOnMainSync {
                    probe?.close()
                    child?.let { (it.parent as? ViewGroup)?.removeView(it) }
                }
            }
        }
    }
}
