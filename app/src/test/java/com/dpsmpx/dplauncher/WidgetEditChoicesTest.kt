// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import com.dpsmpx.dplauncher.core.*
import org.junit.Assert.*
import org.junit.Test
import com.dpsmpx.dplauncher.WidgetEditAction.*

class WidgetEditChoicesTest{
    @Test fun placedResizableWidgetKeepsActionOrder(){
        assertEquals(listOf(REMOVE,WIDTH,HEIGHT,PLACE,INLINE,GRID,SHELF,UP,DOWN),
            WidgetEditChoices.actions(true,false,true,true,1,3))
    }
    @Test fun shelfWidgetOmitsGridOnlyActions(){
        assertEquals(listOf(REMOVE,WIDTH,PLACE,DOWN),WidgetEditChoices.actions(true,false,false,false,0,2))
    }
    @Test fun unavailableWidgetOnlyOffersSafeActions(){
        assertEquals(listOf(RECOVER,HEALTH,REMOVE,UP),WidgetEditChoices.actions(false,true,true,true,1,2))
        assertEquals(listOf(HEALTH,REMOVE),WidgetEditChoices.actions(false,false,false,false,0,1))
    }
    @Test fun invalidIndexNeverProducesActions(){
        for(i in listOf(-1,2,Int.MAX_VALUE))assertTrue(WidgetEditChoices.actions(true,true,true,true,i,2).isEmpty())
    }
    @Test fun staleRecordAndOrientationAreRejected(){
        val record=WidgetRecord(7,160,false)
        assertTrue(WidgetEditChoices.current(record,record.copy(),Orientation.PORTRAIT,Orientation.PORTRAIT))
        assertFalse(WidgetEditChoices.current(record,null,Orientation.PORTRAIT,Orientation.PORTRAIT))
        assertFalse(WidgetEditChoices.current(record,record.copy(heightDp=192),Orientation.PORTRAIT,Orientation.PORTRAIT))
        assertFalse(WidgetEditChoices.current(record,record,Orientation.PORTRAIT,Orientation.LANDSCAPE))
    }
    @Test fun widthChoicesAreBounded(){
        assertEquals(false,WidgetEditChoices.widthAt(0))
        assertEquals(true,WidgetEditChoices.widthAt(1))
        assertNull(WidgetEditChoices.widthAt(-1))
        assertNull(WidgetEditChoices.widthAt(2))
    }
    @Test fun heightChoicesAreBoundedAndStable(){
        assertEquals(listOf(96,128,160,192,256,320),WidgetEditChoices.heights)
        assertEquals(96,WidgetEditChoices.heightAt(0))
        assertEquals(320,WidgetEditChoices.heightAt(5))
        assertNull(WidgetEditChoices.heightAt(-1))
        assertNull(WidgetEditChoices.heightAt(6))
    }
}
