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
        g.down(10f,10f);assertNull(g.up(10f,100f,100))
    }
    @Test fun backIgnoresVerticalMotionBeforeAndAfterArming(){
        for(edge in listOf(NavEdge.LEFT,NavEdge.RIGHT)){
            val start=if(edge==NavEdge.LEFT)8f else 392f
            val sign=if(edge==NavEdge.LEFT)1f else -1f
            for(vertical in listOf(-280f,280f)){
                val g=NavGesture(edge)
                g.down(start,300f)
                g.move(start,300f+vertical,10);assertFalse(g.backReady())
                g.move(start+sign*50f,300f+vertical,20);assertTrue(g.backReady())
                g.move(start+sign*50f,300f-vertical,30);assertTrue(g.backReady())
                assertEquals(NavAction.BACK,g.up(start+sign*50f,300f-vertical,40))
                assertFalse(g.backReady())
            }
            // Final event may be the first event beyond the horizontal threshold.
            val g=NavGesture(edge);g.down(start,300f)
            assertEquals(NavAction.BACK,g.up(start+sign*50f,580f,50))
        }
    }
    @Test fun backHysteresisOnlyDisarmsNearOriginalEdgeAndCanRearm(){
        for(edge in listOf(NavEdge.LEFT,NavEdge.RIGHT)){
            val start=if(edge==NavEdge.LEFT)10f else 390f
            val sign=if(edge==NavEdge.LEFT)1f else -1f
            val g=NavGesture(edge,44f)
            g.down(start,300f);g.move(start+sign*43f,550f,10);assertFalse(g.backReady())
            g.move(start+sign*44f,10f,20);assertTrue(g.backReady())
            g.move(start+sign*23f,590f,30);assertTrue(g.backReady())
            g.move(start+sign*22f,100f,40);assertFalse(g.backReady())
            g.move(start+sign*30f,500f,50);assertFalse(g.backReady())
            g.move(start+sign*45f,100f,60);assertTrue(g.backReady())
            assertEquals(NavAction.BACK,g.up(start+sign*30f,500f,70))
            g.down(start,300f);g.move(start+sign*60f,100f,10)
            assertNull(g.up(start+sign*5f,550f,20))
            g.down(start,300f);g.move(start+sign*60f,100f,10);g.cancel()
            assertFalse(g.backReady());assertNull(g.up(start+sign*60f,500f,20))
        }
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
        g.down(100f,600f);assertEquals(NavAction.HOME,g.up(280f,530f,500))
    }
}
