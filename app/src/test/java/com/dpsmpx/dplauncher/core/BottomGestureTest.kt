// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test

class BottomGestureTest{
    private val all=BottomZones(true,true,true)
    @Test fun diagonalHomeAndTimerRecents(){
        val g=BottomGesture()
        g.down(100f,600f,0,all);g.move(128f,540f,100)
        assertEquals(BottomPhase.HOME,g.up(128f,540f,150).phase)
        g.down(100f,600f,0,all);g.move(100f,530f,100)
        assertEquals(BottomPhase.HOME,g.tick(399).phase)
        assertEquals(BottomPhase.RECENTS,g.tick(400).phase)
        assertEquals(BottomPhase.RECENTS,g.up(104f,525f,450).phase)
    }
    @Test fun carouselSelectionConfirmCancelAndNoReleaseAccident(){
        val g=BottomGesture()
        fun enter(){g.down(100f,600f,0,all);g.move(100f,530f,100);assertEquals(BottomPhase.CAROUSEL,g.move(140f,530f,150).phase)}
        enter();g.move(220f,530f,200)
        assertEquals(BottomPhase.OPEN,g.move(220f,562f,250).phase)
        val open=g.up(220f,570f,300);assertEquals(BottomPhase.OPEN,open.phase);assertEquals(2,open.offset)
        enter();assertEquals(BottomPhase.CANCEL,g.up(140f,480f,200).phase)
        enter();assertEquals(BottomPhase.CANCEL,g.up(140f,530f,200).phase)
        enter();g.cancel();assertEquals(BottomPhase.CANCEL,g.up(140f,570f,200).phase)
    }
    @Test fun confirmsAtAnyHeightAfterLateralMovementOrVerticalReversal(){
        val g=BottomGesture()
        for(height in listOf(120f,340f,530f)){
            g.down(100f,600f,0,all);g.move(100f,height,100)
            g.move(140f,height,120);g.move(220f,height-30f,140)
            val chosen=g.current().offset
            assertEquals(BottomPhase.CAROUSEL,g.current().phase)
            assertEquals(BottomPhase.OPEN,g.move(220f,height-4f,180).phase)
            assertEquals(chosen,g.up(220f,height+2f,190).offset)
        }
        g.down(100f,600f,0,all);g.move(100f,400f,100);g.move(140f,400f,120)
        assertEquals(BottomPhase.CANCEL,g.move(140f,300f,140).phase)
        assertEquals(BottomPhase.OPEN,g.move(140f,325f,160).phase)
        assertEquals(BottomPhase.CANCEL,g.move(140f,290f,180).phase)
        assertEquals(BottomPhase.CANCEL,g.up(140f,290f,190).phase)
    }
    @Test fun continuousScrollClampsWithoutDeadTravelAndFreezesOnVertical(){
        val g=BottomGesture()
        g.down(200f,600f,0,all);g.move(200f,500f,100);g.move(160f,500f,120)
        g.setCardCount(3)
        val p=g.current().position
        assertTrue(g.move(150f,500f,130).position>p)
        assertEquals(2f,g.move(-100f,500f,140).position,0f)
        assertTrue(g.move(-80f,500f,150).position<2f)
        val before=g.current()
        assertEquals(BottomPhase.OPEN,g.move(-79f,530f,160).phase)
        assertEquals(before.offset,g.current().offset)
        assertEquals(before.position,g.current().position,0f)
        g.setCardCount(1);assertEquals(0f,g.current().position,0f)
        g.cancel();assertEquals(0f,g.current().position,0f)
    }
    @Test fun independentZonesAndThresholds(){
        val g=BottomGesture(32f,64f,56f)
        g.down(100f,600f,0,BottomZones(false,true,false));g.move(100f,550f,100)
        assertEquals(BottomPhase.CANCEL,g.up(100f,550f,500).phase)
        g.down(100f,600f,0,BottomZones(false,true,false));g.move(100f,520f,100)
        assertEquals(BottomPhase.RECENTS,g.up(100f,520f,450).phase)
        g.down(100f,600f,0,BottomZones(true,false,false));g.move(100f,560f,100)
        assertEquals(BottomPhase.HOME,g.up(100f,560f,500).phase)
    }
    @Test fun reverseAndMalformedInputDoNotNavigate(){
        val g=BottomGesture()
        g.down(100f,600f,0,all);g.move(100f,530f,100);g.tick(450)
        assertEquals(BottomPhase.CANCEL,g.up(100f,590f,500).phase)
        g.down(100f,600f,0,all);g.move(Float.NaN,530f,100)
        assertEquals(BottomPhase.CANCEL,g.up(100f,530f,500).phase)
        g.down(100f,600f,0,all);g.move(100f,530f,100)
        assertEquals(BottomPhase.CANCEL,g.up(100f,530f,99).phase)
    }
}
