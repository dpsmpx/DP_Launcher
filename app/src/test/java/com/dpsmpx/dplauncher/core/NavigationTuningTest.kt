// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class NavigationTuningTest{
    @Test fun exposedChoicesStayWithinServiceRanges(){
        NavigationTuning.widths.forEach{assertEquals(it,NavigationTuning.width(it))}
        NavigationTuning.sideHeights.forEach{assertEquals(it,NavigationTuning.sideHeight(it))}
        NavigationTuning.sideDistances.forEach{assertEquals(it,NavigationTuning.sideDistance(it))}
        NavigationTuning.bottomHeights.forEach{assertEquals(it,NavigationTuning.bottomHeight(it))}
        NavigationTuning.bottomDistances.forEach{assertEquals(it,NavigationTuning.bottomDistance(it))}
        NavigationTuning.holdTimes.forEach{assertEquals(it,NavigationTuning.hold(it))}
    }
    @Test fun invalidSettingsClampWithoutChangingActionOrPermission(){
        assertEquals(4,NavigationTuning.width(-1));assertEquals(24,NavigationTuning.width(999))
        assertEquals(40,NavigationTuning.sideHeight(0));assertEquals(80,NavigationTuning.sideHeight(999))
        assertEquals(32,NavigationTuning.sideDistance(0));assertEquals(64,NavigationTuning.sideDistance(999))
        assertEquals(8,NavigationTuning.bottomHeight(0));assertEquals(80,NavigationTuning.bottomHeight(999))
        assertEquals(24,NavigationTuning.bottomDistance(0));assertEquals(100,NavigationTuning.bottomDistance(999))
        assertEquals(200,NavigationTuning.hold(0));assertEquals(600,NavigationTuning.hold(999))
        assertEquals(13,NavigationTuning.resetKeys.toSet().size)
        for(key in listOf("enabled","leftAction","rightAction","bottomMode","tapThrough","carouselEnabled","indicator","feedback","haptic")){
            assertFalse(NavigationTuning.resetKeys.contains(key))
        }
    }
}
