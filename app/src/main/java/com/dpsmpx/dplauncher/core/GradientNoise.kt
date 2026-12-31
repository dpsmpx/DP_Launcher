// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import kotlin.math.floor

/** Smooth 3D gradient noise. A fixed permutation keeps previews and live scenes in sync. */
internal object GradientNoise {
    private val permutation = IntArray(256) { it }.apply { shuffle(kotlin.random.Random(42)) }
    private fun hash(i: Int) = permutation[i and 255]
    private fun fade(v: Double) = v*v*v*(v*(v*6-15)+10)
    private fun mix(a: Double, b: Double, f: Double) = a + f*(b-a)

    private fun dot(index: Int, x: Double, y: Double, z: Double): Double {
        val h = hash(index) and 15
        val u = if (h < 8) x else y
        val v = if (h < 4) y else if (h == 12 || h == 14) x else z
        return (if (h and 1 == 0) u else -u) + (if (h and 2 == 0) v else -v)
    }

    fun sample(x: Double, y: Double, z: Double): Double {
        val i = floor(x).toLong().toInt()
        val j = floor(y).toLong().toInt()
        val k = floor(z).toLong().toInt()
        val u = x-floor(x)
        val v = y-floor(y)
        val w = z-floor(z)
        val fx = fade(u)
        val fy = fade(v)
        val a = hash(i)+j
        val b = hash(i+1)+j
        val aa = hash(a)+k
        val ab = hash(a+1)+k
        val ba = hash(b)+k
        val bb = hash(b+1)+k
        return mix(
            mix(mix(dot(aa,u,v,w),dot(ba,u-1,v,w),fx),
                mix(dot(ab,u,v-1,w),dot(bb,u-1,v-1,w),fx),fy),
            mix(mix(dot(aa+1,u,v,w-1),dot(ba+1,u-1,v,w-1),fx),
                mix(dot(ab+1,u,v-1,w-1),dot(bb+1,u-1,v-1,w-1),fx),fy),
            fade(w))
    }
}
