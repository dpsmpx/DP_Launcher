// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.graphics.*
import com.dpsmpx.dplauncher.core.ContourGrid
import com.dpsmpx.dplauncher.core.SceneContour
import com.dpsmpx.dplauncher.core.SegmentSink

internal class ContourRenderer : SegmentSink {
    private val grid = ContourGrid()
    private val path = Path()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private var palette: Palette? = null
    private var previousLayer: SceneContour? = null
    private var previousWidth = 0
    private var previousHeight = 0
    private var previousTime = 0.0

    override fun line(x0: Float, y0: Float, x1: Float, y1: Float) {
        path.moveTo(x0,y0)
        path.lineTo(x1,y1)
    }

    fun draw(canvas: Canvas, layer: SceneContour, seconds: Double, intensity: Int) {
        if (intensity == 0) return
        val w = canvas.width
        val h = canvas.height
        val time = if (layer.field.timed && layer.speed != 0f) seconds else 0.0
        if (previousLayer !== layer || previousWidth != w || previousHeight != h || previousTime != time) {
            path.rewind()
            grid.trace(layer,w,h,time,this)
            previousLayer = layer
            previousWidth = w
            previousHeight = h
            previousTime = time
        }
        paint.strokeWidth = (minOf(w,h)*layer.width).coerceAtLeast(1f)
        if (layer.mix == null) {
            palette = null
            paint.shader = null
            paint.color = layer.colors.first()
        } else {
            val map = palette ?: Palette().also { palette = it }
            paint.color = Color.WHITE
            paint.shader = map.shader(layer,seconds,w,h)
        }
        paint.alpha = paint.alpha*intensity/100
        canvas.drawPath(path,paint)
    }

    /** Filter a small reusable color map instead of evaluating script expressions per screen pixel. */
    private class Palette {
        private val side = 64
        private val pixels = IntArray(side*side)
        private val bitmap = Bitmap.createBitmap(side,side,Bitmap.Config.ARGB_8888)
        private val shader = BitmapShader(bitmap,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP)
        private val matrix = Matrix()
        private var previous: SceneContour? = null

        fun shader(layer: SceneContour, seconds: Double, w: Int, h: Int): Shader {
            if (previous !== layer || (layer.speed != 0f && layer.mix?.timed == true)) {
                for (j in 0 until side) for (i in 0 until side) {
                    pixels[j*side+i] = layer.color(i.toDouble()/(side-1),j.toDouble()/(side-1),seconds)
                }
                bitmap.setPixels(pixels,0,side,0,0,side,side)
                previous = layer
            }
            matrix.setScale(w.toFloat()/(side-1),h.toFloat()/(side-1))
            matrix.preTranslate(-.5f,-.5f)
            shader.setLocalMatrix(matrix)
            return shader
        }
    }
}
