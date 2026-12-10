// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class EdgeTapTest{
    @Test fun stationaryShortTapAndSlop(){
        val t=EdgeTap(8f)
        t.down(100f,100f,10)
        t.move(103f,104f,80)
        assertTrue(t.up(104f,104f,110))
        assertFalse(t.up(104f,104f,120))
    }
    @Test fun excursionsNeverBecomeTapsAgain(){
        val t=EdgeTap(8f)
        for((x,y) in listOf(109f to 100f,100f to 109f,106f to 106f)){
            t.down(100f,100f,10);t.move(x,y,20);t.move(100f,100f,30)
            assertFalse(t.up(100f,100f,40))
        }
    }
    @Test fun longCancelledAndInvalidEventsNeverRelay(){
        val t=EdgeTap(8f)
        t.down(10f,10f,0);assertFalse(t.up(10f,10f,221))
        t.down(10f,10f,0);t.cancel();assertFalse(t.up(10f,10f,20))
        t.down(10f,10f,0);t.move(Float.NaN,10f,10);assertFalse(t.up(10f,10f,20))
        t.down(10f,10f,100);t.move(10f,10f,120);assertFalse(t.up(10f,10f,110))
    }
}
