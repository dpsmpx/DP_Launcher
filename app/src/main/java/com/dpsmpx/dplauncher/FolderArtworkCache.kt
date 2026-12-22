// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.graphics.Bitmap
import android.graphics.Canvas

/** UI thread, one HOME activity. Keys contain only bundled artwork, never app or profile IDs. */
internal class FolderArtworkCache {
    companion object {
        const val MAX_BYTES = 512 * 1024
        const val MAX_ENTRIES = 32
        const val MIN_SIDE = 32
        const val MAX_SIDE = 160
    }

    private data class Key(val resource: Int, val color: Int, val side: Int)
    private val images = HashMap<Key, Bitmap>()
    private var paused = false
    var bytes = 0
        private set

    // Only the debug first-frame probe opens a measurement interval.
    class Sample {
        var builds = 0
        var hits = 0
        var direct = 0
        var buildNs = 0L
        var bytes = 0
    }
    private var sample: Sample? = null
    fun beginFrame() { sample = Sample() }
    fun endFrame(): Sample? = sample.also { it?.bytes = bytes; sample = null }
    fun direct() { sample?.let { it.direct++ } }

    fun release() {
        paused = true
        // RenderThread can still have a reference in a display list. Never recycle here.
        images.clear()
        bytes = 0
    }

    fun resume() { paused = false }

    fun image(resource: Int, color: Int, side: Int, source: FolderIconDrawable): Bitmap? {
        if (paused || resource == 0 || side !in MIN_SIDE..MAX_SIDE) return null
        val key = Key(resource, color, side)
        val trace = sample
        images[key]?.let {
            if (trace != null) trace.hits++
            return it
        }
        // Keep a stable working set. Scrolling a larger grid must not evict and
        // reallocate the entire visible set on each invalidation.
        if (images.size >= MAX_ENTRIES || side * side * 4 > MAX_BYTES - bytes) return null
        val start = if (trace != null) System.nanoTime() else 0L
        val image = try {
            val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
            if (bitmap.allocationByteCount > MAX_BYTES - bytes) return null
            source.drawArtwork(Canvas(bitmap), side, side, 0, 0)
            bitmap
        } catch (_: OutOfMemoryError) {
            release()
            return null
        } catch (_: IllegalArgumentException) {
            // A vendor drawable may reject a software canvas.
            return null
        }
        images[key] = image
        bytes += image.allocationByteCount
        if (trace != null) {
            trace.builds++
            trace.buildNs += System.nanoTime() - start
        }
        return image
    }
}
