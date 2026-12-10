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
