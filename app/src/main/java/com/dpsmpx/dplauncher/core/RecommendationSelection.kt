// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** Dialog-local choices only; no permission to archive until HOME revalidates. */
internal class RecommendationSelection(size:Int){
    private val checked=BooleanArray(size)
    val any:Boolean get()=checked.any{it}
    fun set(index:Int,value:Boolean){if(index in checked.indices)checked[index]=value}
    fun snapshot():BooleanArray=checked.copyOf()
}
