// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class NavigationAvailabilityTest{
    @Test fun allTransientConditionsBlockAttachment(){
        for(connected in listOf(false,true))for(requested in listOf(false,true))
        for(zones in listOf(false,true))for(exploration in listOf(false,true))
        for(screen in listOf(false,true))for(attached in listOf(false,true)){
            val allowed=connected&&requested&&zones&&!exploration&&screen
            val state=NavigationAvailability.resolve(connected,requested,zones,exploration,screen,attached)
            assertEquals(allowed,NavigationAvailability.canAttach(connected,requested,zones,exploration,screen))
            assertEquals(allowed&&attached,state==NavigationAvailability.ACTIVE)
            assertEquals(allowed&&!attached,state==NavigationAvailability.WAITING)
            if(connected&&requested&&zones&&exploration)assertEquals(NavigationAvailability.TOUCH_EXPLORATION,state)
        }
    }
    @Test fun screenRequiresAllFourIndependentSignals(){
        for(signal in listOf(false,true))for(interactive in listOf(false,true))
        for(unlocked in listOf(false,true))for(displayOn in listOf(false,true)){
            assertEquals(signal&&interactive&&unlocked&&displayOn,
                NavigationScreenPolicy.ready(signal,interactive,unlocked,displayOn))
        }
    }
    @Test fun observationIsLimitedToEnabledInteractiveSessions(){
        for(connected in listOf(false,true))for(requested in listOf(false,true))
        for(zones in listOf(false,true))for(signal in listOf(false,true))for(interactive in listOf(false,true)){
            assertEquals(connected&&requested&&zones&&signal&&interactive,
                NavigationScreenPolicy.observe(connected,requested,zones,signal,interactive))
        }
    }
    @Test fun explorationStopsScreenPollingAndTapObservationRequiresEveryCondition(){
        for(connected in listOf(false,true))for(requested in listOf(false,true))
        for(zones in listOf(false,true))for(signal in listOf(false,true))
        for(interactive in listOf(false,true))for(exploration in listOf(false,true)){
            assertEquals(connected&&requested&&zones&&signal&&interactive&&!exploration,
                NavigationScreenPolicy.observe(connected,requested,zones,signal,interactive,exploration))
        }
        for(usable in listOf(false,true))for(capable in listOf(false,true))
            assertEquals(usable&&capable,NavigationScreenPolicy.observeTapWindows(usable,capable))
    }
    @Test fun identicalWindowsAreKeptDuringBoundedAttachOnly(){
        for(force in listOf(false,true))for(same in listOf(false,true))
        for(laidOut in listOf(false,true))for(deadline in listOf(0L,99L,100L,101L)){
            assertEquals(!force&&same&&(laidOut||deadline>100L),
                NavigationScreenPolicy.keepWindows(force,same,laidOut,100L,deadline))
        }
    }
    @Test fun wakeBeforeKeyguardDismissalIsNotReady(){
        assertFalse(NavigationScreenPolicy.ready(false,false,false,false))
        assertFalse(NavigationScreenPolicy.ready(true,true,false,true))
        assertFalse(NavigationScreenPolicy.ready(true,true,true,false))
        assertTrue(NavigationScreenPolicy.ready(true,true,true,true))
        assertFalse(NavigationScreenPolicy.ready(false,true,true,true))
    }
    @Test fun explorationSuspendsAndResumesWithoutChangingUserIntent(){
        fun state(exploration:Boolean,screen:Boolean,attached:Boolean,requested:Boolean=true)=
            NavigationAvailability.resolve(true,requested,true,exploration,screen,attached)
        assertEquals(NavigationAvailability.ACTIVE,state(false,true,true))
        assertEquals(NavigationAvailability.TOUCH_EXPLORATION,state(true,true,true))
        assertEquals(NavigationAvailability.TOUCH_EXPLORATION,state(true,true,false))
        assertEquals(NavigationAvailability.SCREEN_LOCKED,state(false,false,false))
        assertEquals(NavigationAvailability.WAITING,state(false,true,false))
        assertEquals(NavigationAvailability.ACTIVE,state(false,true,true))
        assertEquals(NavigationAvailability.PAUSED,state(false,true,false,false))
    }
}
