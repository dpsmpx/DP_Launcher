// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import com.dpsmpx.dplauncher.core.NavigationAvailability

internal object NavigationStatusLabels{
    fun full(state:NavigationAvailability)=when(state){
        NavigationAvailability.DISCONNECTED->R.string.nav_disconnected
        NavigationAvailability.PAUSED->R.string.nav_status_paused
        NavigationAvailability.NO_ZONES->R.string.nav_status_no_zones
        NavigationAvailability.TOUCH_EXPLORATION->R.string.nav_status_exploration
        NavigationAvailability.SCREEN_LOCKED->R.string.nav_status_locked
        NavigationAvailability.WAITING->R.string.nav_status_waiting
        NavigationAvailability.ACTIVE->R.string.nav_active
    }
    fun short(state:NavigationAvailability)=when(state){
        NavigationAvailability.DISCONNECTED->R.string.nav_short_disconnected
        NavigationAvailability.PAUSED->R.string.nav_short_paused
        NavigationAvailability.NO_ZONES->R.string.nav_short_no_zones
        NavigationAvailability.TOUCH_EXPLORATION->R.string.nav_short_exploration
        NavigationAvailability.SCREEN_LOCKED->R.string.nav_short_locked
        NavigationAvailability.WAITING->R.string.nav_short_waiting
        NavigationAvailability.ACTIVE->R.string.nav_short_active
    }
}
