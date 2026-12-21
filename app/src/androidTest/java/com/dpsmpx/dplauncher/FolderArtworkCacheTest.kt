// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.ComponentCallbacks2
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.drawable.ColorDrawable
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.Entry
import com.dpsmpx.dplauncher.core.FolderSymbols
import com.dpsmpx.dplauncher.core.Kind
import com.dpsmpx.dplauncher.core.Workspace
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FolderArtworkCacheTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val context = inst.targetContext
    private val base = Entry("category:games", Kind.FOLDER, "Games", Workspace.ROOT, 0, 0)
    private val cache = FolderArtworkCache()

    private fun icon(entry: Entry = base, store: FolderArtworkCache? = cache) =
        FolderIconDrawable.make(context, entry, null, store)

    // Drive the same target-size hint as the hardware ImageView, using a
    // software destination so the premultiplied pixels can be compared exactly.
    private fun pixels(icon: FolderIconDrawable, side: Int = 96, target: Int = side,
                       height: Int = side): Bitmap {
        val result = Bitmap.createBitmap(side + 6, height + 8, Bitmap.Config.ARGB_8888)
        icon.setBounds(3, 4, side + 3, height + 4)
        icon.targetPixels = target
        icon.draw(Canvas(result))
        return result
    }

    @Test fun everyBundledSymbolMatchesTheOriginalAtMultipleSizes() {
        for (symbol in FolderSymbols.keys) {
            val entry = base.copy(folderSymbol = symbol)
            val reference = icon(entry, null)
            val subject = icon(entry)
            cache.release()
            cache.resume()
            cache.beginFrame()
            for (size in listOf(48, 77, 144)) {
                val expected = pixels(reference, size)
                assertTrue("$symbol at $size", expected.sameAs(pixels(subject, size)))
                assertTrue("cached $symbol at $size", expected.sameAs(pixels(icon(entry), size)))
            }
            val stats = checkNotNull(cache.endFrame())
            assertEquals(3, stats.builds)
            assertEquals(3, stats.hits)
            assertEquals(0, stats.direct)
            assertTrue(stats.buildNs >= 0)
        }
    }

    @Test fun resolvedArtworkSharesOnlyIdenticalColorSymbolAndPhysicalSize() {
        cache.beginFrame()
        val games = pixels(icon())
        val same = pixels(icon(base.copy(id = "folder:another", folderSymbol = "games")))
        assertTrue(games.sameAs(same))
        val blue = base.copy(folderColor = Color.BLUE)
        assertFalse(games.sameAs(pixels(icon(blue))))
        assertFalse(pixels(icon(blue)).sameAs(pixels(icon(blue.copy(folderSymbol = "weather")))))
        pixels(icon(), 48)
        assertTrue(games.sameAs(pixels(icon())))
        val stats = checkNotNull(cache.endFrame())
        assertEquals(4, stats.builds)
        assertEquals(3, stats.hits)
        assertTrue(stats.bytes in 1..FolderArtworkCache.MAX_BYTES)
        assertEquals(0, stats.direct)
        assertNull(cache.endFrame())
    }

    @Test fun childMissingChildAlphaAndFilterNeverContaminateTheSharedIcon() {
        val subject = icon()
        val games = pixels(subject)
        cache.beginFrame()
        val custom = base.copy(folderIcon = "local")
        val child = FolderIconDrawable.make(context, custom, ColorDrawable(Color.RED), cache)
        assertFalse(games.sameAs(pixels(child)))
        assertTrue(games.sameAs(pixels(icon(custom))))
        subject.alpha = 120
        assertTrue(pixels(icon(store = null).apply { alpha = 120 }).sameAs(pixels(subject)))
        subject.alpha = 255
        subject.colorFilter = PorterDuffColorFilter(Color.GREEN, PorterDuff.Mode.SRC_IN)
        assertFalse(games.sameAs(pixels(subject)))
        subject.colorFilter = null
        assertTrue(games.sameAs(pixels(subject)))
        val stats = checkNotNull(cache.endFrame())
        assertEquals(0, stats.builds)
        assertEquals(1, stats.hits)
        assertEquals(4, stats.direct)
    }

    @Test fun invalidScaleNonSquareAndOversizeKeepVectorGeometry() {
        val subject = icon()
        val reference = icon(store = null)
        cache.beginFrame()
        for (side in listOf(24, 161, 240)) {
            assertTrue(pixels(reference, side).sameAs(pixels(subject, side)))
        }
        assertTrue(pixels(reference, height = 72).sameAs(pixels(subject, height = 72)))
        assertTrue(pixels(reference).sameAs(pixels(subject, target = 0)))
        val stats = checkNotNull(cache.endFrame())
        assertEquals(5, stats.direct)
        assertEquals(0, stats.bytes)
    }

    @Test fun saturatedCachePreservesTheWorkingSetAndRespectsBothLimits() {
        for (side in listOf(32, 160)) {
            cache.release()
            cache.resume()
            cache.beginFrame()
            for (key in FolderSymbols.keys) pixels(icon(base.copy(folderSymbol = key)), side)
            val first = checkNotNull(cache.endFrame())
            assertTrue(first.bytes in 1..FolderArtworkCache.MAX_BYTES)
            assertTrue(first.builds in 1..FolderArtworkCache.MAX_ENTRIES)
            assertEquals(FolderSymbols.keys.size, first.builds + first.direct)
            assertTrue(first.direct > 0)
            cache.beginFrame()
            for (key in FolderSymbols.keys) pixels(icon(base.copy(folderSymbol = key)), side)
            val second = checkNotNull(cache.endFrame())
            assertEquals(0, second.builds)
            assertEquals(first.builds, second.hits)
            assertEquals(first.bytes, second.bytes)
        }
    }

    @Test @Suppress("DEPRECATION")
    fun homeRespondsToMemoryPressureWithoutInvalidatingAttachedIcons() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("dpDisposable") == "true")
        HomeGestureTest().exercise(false) { home ->
            inst.runOnMainSync {
                val store = home.folderArtwork
                val subject = icon(store = store)
                val original = pixels(subject)
                val before = store.bytes
                assertTrue(before > 0)
                home.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
                assertEquals(before, store.bytes)
                for (level in listOf(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW,
                    ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL, ComponentCallbacks2.TRIM_MEMORY_BACKGROUND)) {
                    home.onTrimMemory(level)
                    assertEquals(0, store.bytes)
                    assertTrue(original.sameAs(pixels(subject)))
                    assertEquals(0, store.bytes)
                    store.resume()
                    assertTrue(original.sameAs(pixels(subject)))
                    assertTrue(store.bytes > 0)
                }
                home.onLowMemory()
                assertEquals(0, store.bytes)
            }
        }
    }
}
