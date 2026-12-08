// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class NavGestureTest{
    @Test fun inwardFromEitherSide(){
        val left=NavGesture(NavEdge.LEFT);left.down(0f,100f)
        assertEquals(NavAction.BACK,left.up(50f,108f,120))
        val right=NavGesture(NavEdge.RIGHT);right.down(400f,100f)
        assertEquals(NavAction.BACK,right.up(350f,100f,120))
    }
    @Test fun rejectsTapsWrongDirectionAndVerticalScroll(){
        val g=NavGesture(NavEdge.LEFT)
        g.down(10f,10f);assertNull(g.up(14f,10f,100))
        g.down(10f,10f);assertNull(g.up(-50f,10f,100))
        g.down(10f,10f);assertNull(g.up(60f,100f,100))
    }
    @Test fun bottomSwipeHomeAndHoldRecents(){
        val g=NavGesture(NavEdge.BOTTOM)
        g.down(100f,600f);g.move(100f,540f,100)
        assertEquals(NavAction.HOME,g.up(100f,520f,150))
        g.down(100f,600f);g.move(100f,530f,100)
        assertEquals(NavAction.RECENTS,g.up(102f,529f,401))
    }
    @Test fun movingAfterHoldResetsAndReverseCancels(){
        val g=NavGesture(NavEdge.BOTTOM)
        g.down(100f,600f);g.move(100f,530f,100);g.move(100f,490f,450)
        assertEquals(NavAction.HOME,g.up(100f,490f,480))
        g.down(100f,600f);g.move(100f,530f,100);g.move(100f,590f,450)
        assertNull(g.up(100f,590f,480))
    }
    @Test fun malformedCoordinatesAndNonMonotonicEventsCancelTheGesture(){
        for(edge in NavEdge.values()){
            val g=NavGesture(edge)
            val (x,y)=when(edge){
                NavEdge.LEFT->60f to 100f
                NavEdge.RIGHT-> -60f to 100f
                NavEdge.BOTTOM->0f to 40f
            }
            g.down(Float.NaN,100f);assertNull(g.up(x,y,100))
            g.down(0f,100f);g.move(Float.POSITIVE_INFINITY,y,100);assertNull(g.up(x,y,150))
            g.down(0f,100f);g.move(x,y,200);assertNull(g.up(x,y,199))
            g.down(0f,100f);assertNull(g.up(x,y,-1))
            g.down(0f,100f);assertNotNull(g.up(x,y,100))
            assertNull(g.up(x,y,200))
        }
    }
    @Test fun invalidRecognizerConfigurationIsRejected(){
        for(threshold in listOf(0f,-1f,Float.NaN,Float.POSITIVE_INFINITY))
            assertTrue(runCatching{NavGesture(NavEdge.LEFT,threshold)}.isFailure)
        assertTrue(runCatching{NavGesture(NavEdge.BOTTOM,44f,0)}.isFailure)
    }
    @Test fun cancelAndSensitivity(){
        val g=NavGesture(NavEdge.BOTTOM,64f)
        g.down(100f,600f);g.move(100f,520f,100);g.cancel()
        assertNull(g.up(100f,520f,500))
        g.down(100f,600f);assertNull(g.up(100f,545f,500))
        g.down(100f,600f);assertNull(g.up(180f,550f,500))
    }
}
