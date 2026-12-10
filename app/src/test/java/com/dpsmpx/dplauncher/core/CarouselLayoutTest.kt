// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class CarouselLayoutTest{
    @Test fun modelsFitShortAndNarrowWindows(){
        for(w in listOf(80f,180f,360f,640f))for(h in listOf(64f,120f,180f,390f)){
            val l=requireNotNull(CarouselLayout.fit(w,h))
            assertTrue(l.scale>0&&l.scale<=1)
            assertTrue(l.modelWidth>0&&l.modelWidth<=w*0.56f)
            assertTrue(l.top+l.modelHeight<h-44f*l.scale)
            assertTrue(l.gap>0)
        }
        assertNull(CarouselLayout.fit(0f,200f))
        assertNull(CarouselLayout.fit(360f,Float.NaN))
    }
    @Test fun farModelsDrawFirstAndSelectedAlwaysLast(){
        for(p in listOf(0f,1.3f,3.8f,11f)){
            val selected=kotlin.math.round(p).toInt()
            val order=CarouselLayout.drawOrder(p,selected,12)
            assertEquals(selected,order.last())
            assertEquals(order.size,order.toSet().size)
            assertTrue(order.all{it in 0..11})
            assertTrue(order.dropLast(1).zipWithNext().all{(a,b)->kotlin.math.abs(a-p)>=kotlin.math.abs(b-p)})
        }
        assertTrue(CarouselLayout.drawOrder(0f,0,0).isEmpty())
    }
}
