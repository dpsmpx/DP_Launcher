// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class MaterialSchemeTest {
    @Test fun dayAndNightHaveReadableTextAndFocusIndicators() {
        assertEquals(21.0,MaterialScheme.contrast(-1,0xff000000.toInt()),0.001)
        for (day in listOf(true,false)) {
            val scheme = MaterialScheme.resolve(day)
            assertSame(scheme,MaterialScheme.resolve(day,scheme))
            with(scheme) {
                for (bg in listOf(surface,container,quiet)) {
                    for (ink in listOf(onSurface,secondaryText,primary,error))
                        assertTrue(MaterialScheme.contrast(ink,bg)>=4.5)
                    assertTrue(MaterialScheme.contrast(outline,bg)>=3.0)
                }
                for ((bg,ink) in listOf(primary to onPrimary,tonal to onTonal,error to onError)) {
                    assertTrue(MaterialScheme.contrast(ink,bg)>=4.5)
                    assertTrue(MaterialScheme.contrast(ink,MaterialScheme.blend(ink,bg,10))>=4.5)
                }
            }
        }
    }

    @Test fun rejectsIncompleteTransparentOrUnreadableSystemRolesAsAUnit() {
        for (day in listOf(true,false)) {
            val d = MaterialScheme.resolve(day)
            for (bad in listOf(d.copy(onSurface=0),d.copy(primary=d.container),d.copy(onTonal=d.tonal),
                d.copy(secondaryText=d.quiet),d.copy(onPrimary=d.primary),MaterialScheme.resolve(!day)))
                assertSame(d,MaterialScheme.resolve(day,bad))
            val valid = d.copy(primary=if (day) 0xff16396a.toInt() else 0xffabcaff.toInt())
            assertSame(valid,MaterialScheme.resolve(day,valid))
        }
    }
}
