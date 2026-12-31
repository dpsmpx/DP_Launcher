// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import kotlin.math.roundToInt

data class SceneContour(
    val field: SceneExpression,
    val scale: Float,
    val speed: Float,
    val width: Float,
    val level: Float,
    val colors: List<Int>,
    val mix: SceneExpression?
) {
    val animated = speed != 0f && (field.timed || mix?.timed == true)

    internal fun color(x: Double, y: Double, seconds: Double): Int {
        if (mix == null) return colors.first()
        val p = mix.sample(x,y,seconds*speed).coerceIn(0.0,1.0)*colors.lastIndex
        val index = p.toInt()
        if (index == colors.lastIndex) return colors.last()
        val a = colors[index]
        val b = colors[index+1]
        var result = 0
        for (shift in 0..24 step 8) {
            val from = (a ushr shift) and 255
            val to = (b ushr shift) and 255
            result = result or ((from+(to-from)*(p-index)).roundToInt() shl shift)
        }
        return result
    }
}

internal fun interface SegmentSink {
    fun line(x0: Float, y0: Float, x1: Float, y1: Float)
}

/** Marching squares with two rolling rows. Work is independent of the screen resolution. */
internal class ContourGrid {
    private val first = DoubleArray(193)
    private val second = DoubleArray(193)

    fun trace(layer: SceneContour, width: Int, height: Int, seconds: Double, sink: SegmentSink) {
        val unit = minOf(width,height).toDouble()
        val cols = (96*width.toDouble()/unit).roundToInt().coerceAtMost(192)
        val rows = (96*height.toDouble()/unit).roundToInt().coerceAtMost(192)
        val dx = width.toDouble()/cols
        val dy = height.toDouble()/rows
        val size = unit*layer.scale
        val time = seconds*layer.speed
        var prev = first
        var curr = second
        for (j in 0..rows) {
            for (i in 0..cols) {
                curr[i] = layer.field.sample(i*dx/size,j*dy/size,time)-layer.level
            }
            if (j > 0) for (i in 1..cols) {
                val a = prev[i-1]
                val b = prev[i]
                val c = curr[i]
                val d = curr[i-1]
                val mask = (if (a>=0) 1 else 0) or (if (b>=0) 2 else 0) or
                    (if (c>=0) 4 else 0) or (if (d>=0) 8 else 0)
                if (mask==0 || mask==15) continue
                val x0 = ((i-1)*dx).toFloat()
                val x1 = (i*dx).toFloat()
                val y0 = ((j-1)*dy).toFloat()
                val y1 = (j*dy).toFloat()
                // Only interpolate edges whose endpoints straddle the requested level.
                fun top() = ((i-1+a/(a-b))*dx).toFloat()
                fun bottom() = ((i-1+d/(d-c))*dx).toFloat()
                fun left() = ((j-1+a/(a-d))*dy).toFloat()
                fun right() = ((j-1+b/(b-c))*dy).toFloat()
                when (mask) {
                    1,14 -> sink.line(x0,left(),top(),y0)
                    2,13 -> sink.line(top(),y0,x1,right())
                    3,12 -> sink.line(x0,left(),x1,right())
                    4,11 -> sink.line(x1,right(),bottom(),y1)
                    6,9 -> sink.line(top(),y0,bottom(),y1)
                    7,8 -> sink.line(x0,left(),bottom(),y1)
                    // Resolve saddle points using the bilinear interpolant.
                    5,10 -> if (a*c > b*d) {
                        sink.line(top(),y0,x1,right())
                        sink.line(x0,left(),bottom(),y1)
                    } else {
                        sink.line(x0,left(),top(),y0)
                        sink.line(x1,right(),bottom(),y1)
                    }
                }
            }
            val swap = prev
            prev = curr
            curr = swap
        }
    }
}
