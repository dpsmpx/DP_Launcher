// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class WidgetShelfLayoutTest{
    private fun tile(id:Int,half:Boolean=true,width:Int=100,min:Int=96,preferred:Int=128)=WidgetTile(id,half,width,min,preferred)
    @Test fun adjacentHalfWidthTilesShareRow(){
        val rows=WidgetShelfLayout.plan(400,300,96,320,listOf(tile(1),tile(2),tile(3,false)))
        assertEquals(listOf(WidgetRow(listOf(WidgetCell(1,1),WidgetCell(2,1)),128),WidgetRow(listOf(WidgetCell(3,2)),128)),rows)
    }
    @Test fun wideProviderFallsBackToFullWidth(){
        val rows=WidgetShelfLayout.plan(400,300,96,320,listOf(tile(1,width=250),tile(2)))
        assertEquals(listOf(2,1),rows.map{it.cells.single().span})
    }
    @Test fun totalHeightBoundAndNoOverlappingRows(){
        val rows=WidgetShelfLayout.plan(400,240,96,320,listOf(tile(1,false),tile(2,false),tile(3,false)))
        assertEquals(listOf(128,112),rows.map{it.height})
        assertEquals(listOf(1,2),rows.flatMap{it.cells}.map{it.id})
    }
    @Test fun narrowWindowOrHugeProviderDoesNotDisplaceOtherTiles(){
        val rows=WidgetShelfLayout.plan(200,150,96,320,listOf(tile(1,width=300),tile(2,min=400),tile(3)))
        assertEquals(listOf(3),rows.flatMap{it.cells}.map{it.id})
        assertTrue(WidgetShelfLayout.plan(200,50,96,320,listOf(tile(1))).isEmpty())
    }
    @Test fun duplicateIdsNeverRenderTwice(){
        val rows=WidgetShelfLayout.plan(400,300,96,320,listOf(tile(1),tile(1),tile(2)))
        assertEquals(listOf(1,2),rows.flatMap{it.cells}.map{it.id})
    }
}
