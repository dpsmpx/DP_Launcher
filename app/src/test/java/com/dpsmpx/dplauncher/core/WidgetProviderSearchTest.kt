// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class WidgetProviderSearchTest{
    private val items=listOf(
        WidgetProviderSearch.Item(0,"Clock (com.example.clock)","ClockWidget"),
        WidgetProviderSearch.Item(1,"Погода (com.example.weather)","WeatherWidget"),
        WidgetProviderSearch.Item(2,"Clock (com.example.clock)","DigitalWidget"))
    @Test fun caseInsensitiveTokensAndStableIdentity(){
        assertEquals(listOf(0,1,2),WidgetProviderSearch.filter(items,"   "))
        assertEquals(listOf(0,2),WidgetProviderSearch.filter(items,"CLOCK"))
        assertEquals(listOf(2),WidgetProviderSearch.filter(items,"digital com.example"))
        assertEquals(listOf(1),WidgetProviderSearch.filter(items,"  ПОГОДА  weather "))
        assertTrue(WidgetProviderSearch.filter(items,"clock weather").isEmpty())
    }
    @Test fun staleResultNeverMatchesNewPendingBinding(){
        assertTrue(WidgetProviderSearch.matchesPendingResult(42,42))
        assertFalse(WidgetProviderSearch.matchesPendingResult(42,41))
        assertFalse(WidgetProviderSearch.matchesPendingResult(-1,-1))
        assertFalse(WidgetProviderSearch.matchesPendingResult(42,-1))
    }
}
