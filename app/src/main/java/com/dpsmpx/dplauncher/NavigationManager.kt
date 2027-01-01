// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.ActivityManager
import android.content.Context
import com.dpsmpx.dplauncher.core.ProcessSample
import com.dpsmpx.dplauncher.core.ServiceSample

internal data class ManagedApp(
    val label: String, val pkg: String, val group: NavigationTaskGroup?,
    val processes: List<ProcessSample>?, val services: List<ServiceSample>?
)

internal data class ManagerSnapshot(
    val availableMiB: Long?, val totalMiB: Long?, val apps: List<ManagedApp>?,
    val processAccess: Boolean, val serviceAccess: Boolean
) {
    companion object {
        fun memory(context: Context): ManagerSnapshot {
            val memory = runCatching {
                ActivityManager.MemoryInfo().also { context.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }
            }.getOrNull()?.takeIf { it.totalMem > 0 && it.availMem in 0..it.totalMem }
            return ManagerSnapshot(memory?.availMem?.div(1048576),memory?.totalMem?.div(1048576),null,false,false)
        }
    }
}

internal fun List<NavigationTaskGroup>.removalPlan() = filter { it.manageable }
    .flatMap { group -> group.tasks.filter { it.id in group.removable } }.distinct()
