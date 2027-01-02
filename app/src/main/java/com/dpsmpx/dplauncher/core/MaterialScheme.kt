// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Opaque sRGB roles. Resolve once per screen, never during a draw pass. */
internal data class MaterialScheme(
    val surface: Int, val container: Int, val onSurface: Int, val secondaryText: Int,
    val primary: Int, val onPrimary: Int, val tonal: Int, val onTonal: Int,
    val error: Int, val onError: Int
) {
    val outline = blend(onSurface,surface,62)
    val quiet = blend(onSurface,container,9)

    private fun readable(): Boolean {
        val backgrounds = listOf(surface,container,quiet)
        return (backgrounds + listOf(onSurface,secondaryText,primary,onPrimary,tonal,onTonal,error,onError))
            .all { it ushr 24 == 255 } &&
            backgrounds.all { bg ->
                listOf(onSurface,secondaryText,primary,error).all { contrast(bg,it) >= 4.5 } &&
                    contrast(outline,bg) >= 3.0
            } && listOf(tonal to onTonal,primary to onPrimary,error to onError).all { (bg,ink) ->
                contrast(bg,ink) >= 4.5 && contrast(blend(ink,bg,10),ink) >= 4.5
            }
    }

    companion object {
        private val light = MaterialScheme(
            0xfff5faf9.toInt(),0xffffffff.toInt(),0xff161d1c.toInt(),0xff404947.toInt(),
            0xff005c55.toInt(),0xffffffff.toInt(),0xffb3eee5.toInt(),0xff003731.toInt(),
            0xffa81816.toInt(),0xffffffff.toInt())
        private val dark = MaterialScheme(
            0xff0e1514.toInt(),0xff1a2221.toInt(),0xffdfe5e3.toInt(),0xffbec9c6.toInt(),
            0xff83d5c9.toInt(),0xff003732.toInt(),0xff064f48.toInt(),0xffa0f2e5.toInt(),
            0xffffb4ab.toInt(),0xff690005.toInt())

        fun resolve(lightUi: Boolean, candidate: MaterialScheme? = null): MaterialScheme =
            candidate?.takeIf { it.readable() && (luminance(it.surface) > 0.5) == lightUi }
                ?: if (lightUi) light else dark

        fun blend(foreground: Int, background: Int, percent: Int): Int {
            fun channel(shift: Int) = (((foreground ushr shift and 255) * percent +
                (background ushr shift and 255) * (100-percent) + 50) / 100) shl shift
            return 0xff000000.toInt() or channel(16) or channel(8) or channel(0)
        }

        private fun luminance(rgb: Int): Double {
            fun linear(shift: Int): Double {
                val c = (rgb ushr shift and 255) / 255.0
                return if (c <= 0.04045) c/12.92 else ((c+0.055)/1.055).pow(2.4)
            }
            return 0.2126*linear(16) + 0.7152*linear(8) + 0.0722*linear(0)
        }

        fun contrast(a: Int,b: Int): Double {
            val x = luminance(a)
            val y = luminance(b)
            return (max(x,y)+0.05)/(min(x,y)+0.05)
        }
    }
}
