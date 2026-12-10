// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class WidgetHostPolicyTest{
    @Test fun hostFailureIsDistinctFromMissingOwnershipAndProvider(){
        assertEquals(WidgetBindingHealth.HOST_UNAVAILABLE,WidgetBindingHealth.resolve(7,null,true))
        assertEquals(WidgetBindingHealth.NOT_OWNED,WidgetBindingHealth.resolve(7,setOf(8),true))
        assertEquals(WidgetBindingHealth.NOT_OWNED,WidgetBindingHealth.resolve(-1,setOf(-1),true))
        assertEquals(WidgetBindingHealth.PROVIDER_UNAVAILABLE,WidgetBindingHealth.resolve(7,setOf(7),false))
        assertEquals(WidgetBindingHealth.READY,WidgetBindingHealth.resolve(7,setOf(7),true))
    }
    @Test fun measuredPixelsBecomePositiveDpAndInvalidGeometryIsRejected(){
        assertEquals(WidgetSizeDp(120,80),WidgetSizeDp.fromPixels(360,240,3f))
        assertEquals(WidgetSizeDp(1,1),WidgetSizeDp.fromPixels(1,1,3f))
        assertEquals(WidgetSizeDp(100,50),WidgetSizeDp.fromPixels(201,101,2f))
        for(d in listOf(0f,-1f,Float.NaN,Float.POSITIVE_INFINITY)){
            assertNull(WidgetSizeDp.fromPixels(120,120,d))
        }
        assertNull(WidgetSizeDp.fromPixels(0,100,2f))
        assertNull(WidgetSizeDp.fromPixels(100,-1,2f))
        assertNull(WidgetSizeDp.fromPixels(100,100,Float.MIN_VALUE))
    }
    @Test fun onlySuccessfulSizeDeliverySuppressesDuplicateUpdates(){
        val delivery=WidgetSizeDelivery()
        val a=WidgetSizeDp(120,80);val b=WidgetSizeDp(80,120)
        assertTrue(delivery.needs(a));assertTrue(delivery.needs(a))
        delivery.delivered(a);assertFalse(delivery.needs(a))
        assertTrue(delivery.needs(b));assertFalse(delivery.needs(a))
        delivery.delivered(b);assertFalse(delivery.needs(b));assertTrue(delivery.needs(a))
        assertTrue(WidgetSizeDelivery().needs(b))
    }
}
