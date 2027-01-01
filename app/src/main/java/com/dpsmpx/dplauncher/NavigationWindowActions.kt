// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.accessibilityservice.AccessibilityService
import android.os.Build
import com.dpsmpx.dplauncher.core.NavAction

/** Return values describe dispatch only. The system owns the transition, and
 * the foreground app controls PiP. Never retry by launching another activity. */
@Suppress("DEPRECATION") // Split is optional and may still be advertised by an OEM.
internal class NavigationWindowActions(
    private val splitAdvertised: () -> Boolean,
    private val send: (Int) -> Boolean
) {
    constructor(service: AccessibilityService) : this(
        {
            Build.VERSION.SDK_INT >= 30 && service.systemActions.any {
                it.id == AccessibilityService.GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN
            }
        },
        service::performGlobalAction
    )

    fun request(action: NavAction) = dispatch(when (action) {
        NavAction.BACK -> AccessibilityService.GLOBAL_ACTION_BACK
        NavAction.HOME -> AccessibilityService.GLOBAL_ACTION_HOME
        NavAction.RECENTS -> AccessibilityService.GLOBAL_ACTION_RECENTS
    })

    private fun dispatch(id: Int) = runCatching { send(id) }.getOrDefault(false)

    fun canToggleSplit() = runCatching { splitAdvertised() }.getOrDefault(false)

    // The active app and available actions can change while the switcher is open.
    fun toggleSplit() = canToggleSplit() && dispatch(AccessibilityService.GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN)
}
