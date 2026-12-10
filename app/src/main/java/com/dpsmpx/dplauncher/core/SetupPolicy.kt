// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** Existing workspaces and explicitly launched diagnostic activities bypass first-run UI. */
object SetupPolicy {
    fun shouldOffer(initialized:Boolean,completed:Boolean,normalLaunch:Boolean,pending:Boolean=false)=
        pending||(!initialized&&!completed&&normalLaunch)
    val densities=listOf(40 to 26,48 to 32,60 to 36,72 to 40)
    fun densityIndex(cell:Int,icon:Int)=densities.indices.minByOrNull{
        kotlin.math.abs(densities[it].first-cell)+kotlin.math.abs(densities[it].second-icon)
    } ?: 1
}
