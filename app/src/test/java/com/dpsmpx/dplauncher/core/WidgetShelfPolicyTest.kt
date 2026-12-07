// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class WidgetShelfPolicyTest{
    @Test fun reservesSpaceAndClampsPreferred(){
        assertEquals(160,WidgetShelfPolicy.height(400,600,48,100,100,160,96,320))
        assertEquals(300,WidgetShelfPolicy.height(400,600,48,100,100,320,96,320))
        assertEquals(180,WidgetShelfPolicy.height(400,600,48,100,180,96,96,320))
    }
    @Test fun rejectsProviderMinimumAndSmallWindow(){
        assertEquals(0,WidgetShelfPolicy.height(150,600,48,200,100,160,96,320))
        assertEquals(0,WidgetShelfPolicy.height(400,200,48,100,120,160,96,320))
        assertEquals(0,WidgetShelfPolicy.height(400,150,100,100,40,96,96,320))
    }
    @Test fun invalidGeometryFailsClosed(){
        assertEquals(0,WidgetShelfPolicy.height(0,600,48,0,0,160,96,320))
        assertEquals(0,WidgetShelfPolicy.height(400,600,0,0,0,160,96,320))
    }
}
