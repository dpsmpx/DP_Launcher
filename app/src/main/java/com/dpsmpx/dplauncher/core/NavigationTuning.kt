// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** Settings and service use the same normalized ranges. No permission state is reset. */
internal object NavigationTuning{
    const val DEFAULT_EDGE=14
    const val DEFAULT_HEIGHT=68
    const val DEFAULT_DISTANCE=44
    const val DEFAULT_BOTTOM=40
    val widths=intArrayOf(4,6,8,14,18,24)
    val sideHeights=intArrayOf(40,50,68,80)
    val sideDistances=intArrayOf(32,44,56,64)
    val bottomHeights=intArrayOf(8,12,16,20,28,40,56,80)
    val bottomDistances=intArrayOf(24,32,44,56,64,80,100)
    val holdTimes=intArrayOf(200,250,300,400,500,600)
    fun width(v:Int)=v.coerceIn(4,24)
    fun sideHeight(v:Int)=v.coerceIn(40,80)
    fun sideDistance(v:Int)=v.coerceIn(32,64)
    fun bottomHeight(v:Int)=v.coerceIn(8,80)
    fun bottomDistance(v:Int)=v.coerceIn(24,100)
    fun hold(v:Int)=v.coerceIn(200,600)
    val resetKeys=listOf("edgeDp","rightEdgeDp","leftHeight","rightHeight","thresholdDp","rightDistance",
        "homeHeight","homeDistance","recentsHeight","recentsDistance","carouselHeight","carouselDistance","holdMs")
}
