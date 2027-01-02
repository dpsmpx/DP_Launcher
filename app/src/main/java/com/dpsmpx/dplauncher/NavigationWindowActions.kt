// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.accessibilityservice.AccessibilityService
import android.os.Build
import android.app.ActivityOptions
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Point
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.provider.Settings
import android.view.Display
import com.dpsmpx.dplauncher.core.NavigationFreeform
import com.dpsmpx.dplauncher.core.WindowBox
import com.dpsmpx.dplauncher.core.WindowMove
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

    companion object {
        // Read-only hint. AOSP can also enable this via Developer options.
        // Never set the flag, change app resize policy or assume a launch succeeded.
        fun freeformSupported(context: Context): Boolean = runCatching {
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_FREEFORM_WINDOW_MANAGEMENT) ||
                Settings.Global.getInt(context.contentResolver,"enable_freeform_support",0) == 1
        }.getOrDefault(false)

        fun screen(context: Context): WindowBox? = runCatching {
            val display = context.getSystemService(DisplayManager::class.java)
                .getDisplay(Display.DEFAULT_DISPLAY) ?: return null
            val point = Point()
            display.getRealSize(point)
            WindowBox(0,0,point.x,point.y)
        }.getOrNull()

        fun launchOptions(context: Context): android.os.Bundle? {
            if (!freeformSupported(context)) return null
            val b = NavigationFreeform.place(screen(context) ?: return null,WindowMove.FLOAT) ?: return null
            return ActivityOptions.makeBasic().setLaunchBounds(Rect(b.x,b.y,b.right,b.bottom)).toBundle()
        }
    }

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
