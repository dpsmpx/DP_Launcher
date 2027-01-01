// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.accessibilityservice.AccessibilityService
import com.dpsmpx.dplauncher.core.NavAction
import org.junit.Assert.*
import org.junit.Test

class NavigationWindowActionsTest {
    @Test fun noRetryOnRefusalOrException() {
        val sent = mutableListOf<Int>()
        val actions = NavigationWindowActions({ error("Unexpected split check") }) {
            sent.add(it)
            if (it == AccessibilityService.GLOBAL_ACTION_RECENTS) throw SecurityException()
            it == AccessibilityService.GLOBAL_ACTION_BACK
        }
        assertFalse(actions.request(NavAction.HOME))
        assertFalse(actions.request(NavAction.RECENTS))
        assertTrue(actions.request(NavAction.BACK))
        assertEquals(listOf(AccessibilityService.GLOBAL_ACTION_HOME,AccessibilityService.GLOBAL_ACTION_RECENTS,
            AccessibilityService.GLOBAL_ACTION_BACK),sent)
    }

    @Suppress("DEPRECATION")
    @Test fun splitChecksAvailabilityAgainAndNeverFallsBackToAnotherAction() {
        val sent = mutableListOf<Int>()
        var available = true
        val actions = NavigationWindowActions({ available }) { sent.add(it) }
        assertTrue(actions.canToggleSplit())
        available = false
        assertFalse(actions.toggleSplit())
        val failed = NavigationWindowActions({ throw SecurityException() }) { sent.add(it) }
        assertFalse(failed.toggleSplit())
        assertTrue(sent.isEmpty())
        available = true
        assertTrue(actions.toggleSplit())
        assertEquals(listOf(AccessibilityService.GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN),sent)
    }
}
