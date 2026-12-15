// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** Bounded retries for one damaged overlay generation. External lifecycle events
 * or successful attachment start a new budget; no infinite addView retry loop. */
internal class NavigationOverlayRecovery{
    private var attempt=0
    fun nextDelay():Long?=when(attempt++){
        0->250L
        1->750L
        2->2_000L
        else->{attempt=3;null}
    }
    fun reset(){attempt=0}
}

internal object HomeNavigationPolicy{
    fun complete(profile:NavigationProfile)=profile.bottom==BottomMode.DP&&
        (profile.left==SideMode.BACK||profile.right==SideMode.BACK)
    // Only positively identified system gesture mode. Never hide three-button
    // or unknown navigation modes, or when DP cannot provide a full fallback.
    fun hide(preferred:Boolean,mode:Int?,ready:Boolean,resumed:Boolean,focused:Boolean,
        desktop:Boolean,multiWindow:Boolean)=preferred&&mode==2&&ready&&resumed&&focused&&desktop&&!multiWindow
}
