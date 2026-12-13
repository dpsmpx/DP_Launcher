// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** User intent remains stored independently of transient system restrictions. */
internal enum class NavigationAvailability{
    DISCONNECTED, PAUSED, NO_ZONES, TOUCH_EXPLORATION, SCREEN_LOCKED, WAITING, ACTIVE;
    companion object{
        fun resolve(connected:Boolean,requested:Boolean,hasZones:Boolean,touchExploration:Boolean,
                    screenAllowed:Boolean,attached:Boolean)=when{
            !connected->DISCONNECTED
            !requested->PAUSED
            !hasZones->NO_ZONES
            touchExploration->TOUCH_EXPLORATION
            !screenAllowed->SCREEN_LOCKED
            !attached->WAITING
            else->ACTIVE
        }
        fun canAttach(connected:Boolean,requested:Boolean,hasZones:Boolean,touchExploration:Boolean,screenAllowed:Boolean)=
            resolve(connected,requested,hasZones,touchExploration,screenAllowed,false)==WAITING
    }
}

/** No overlays during screen-off, keyguard, doze, missing display or an uncertain query.
 * Observe only an interactive, user-enabled session with configured zones.
 */
internal object NavigationScreenPolicy{
    fun ready(screenSignal:Boolean,interactive:Boolean,unlocked:Boolean,displayOn:Boolean)=
        screenSignal&&interactive&&unlocked&&displayOn
    fun observe(connected:Boolean,requested:Boolean,hasZones:Boolean,screenSignal:Boolean,interactive:Boolean,
        touchExploration:Boolean=false)=connected&&requested&&hasZones&&screenSignal&&interactive&&!touchExploration
    // Subscribe only to window-state invalidation, only when forwarding is usable.
    fun observeTapWindows(usable:Boolean,capable:Boolean)=usable&&capable
    /** Do not churn an identical generation while its asynchronous attach is pending. */
    fun keepWindows(force:Boolean,same:Boolean,laidOut:Boolean,now:Long,deadline:Long)=
        !force&&same&&(laidOut||deadline>now)
}
