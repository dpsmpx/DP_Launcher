// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test
class WallpaperPolicyTest{
    @Test fun noAnimationWhenNotVisibleReadyOrInteractive(){
        val c=WallpaperConfig()
        assertTrue(WallpaperPolicy.animate(c,true,true,true,false))
        assertFalse(WallpaperPolicy.animate(c,false,true,true,false))
        assertFalse(WallpaperPolicy.animate(c,true,false,true,false))
        assertFalse(WallpaperPolicy.animate(c,true,true,false,false))
        assertFalse(WallpaperPolicy.animate(c,true,true,true,true))
    }
    @Test fun mediaResourcesRequireVisibleInteractiveSurfaceButKeepStaticImages(){
        for(visible in listOf(false,true))for(ready in listOf(false,true))for(interactive in listOf(false,true)){
            val expected=visible&&ready&&interactive
            assertEquals(expected,WallpaperPolicy.resourcesActive(visible,ready,interactive))
            assertEquals(expected,WallpaperPolicy.mediaActive(WallpaperConfig(still=true),visible,ready,interactive))
            assertFalse(WallpaperPolicy.mediaActive(WallpaperConfig(solidColor=0xff112233.toInt()),visible,ready,interactive))
        }
        assertTrue(WallpaperPolicy.mediaActive(WallpaperConfig(still=true),true,true,true))
        assertFalse(WallpaperPolicy.animate(WallpaperConfig(still=true),true,true,true,false))
        assertFalse(WallpaperPolicy.animate(WallpaperConfig(),true,true,true,true))
    }
    @Test fun staticZeroSpeedAndZeroIntensityStopLoop(){
        for(c in listOf(WallpaperConfig(still=true),WallpaperConfig(speed=0),WallpaperConfig(intensity=0)))
            assertFalse(WallpaperPolicy.animate(c,true,true,true,false))
    }
    @Test fun boundedConfigReusesValidInstance(){
        val valid=WallpaperConfig(fps=30,speed=0,intensity=100)
        assertSame(valid,valid.bounded())
        val invalid=valid.copy(fps=99,speed=-1,intensity=101)
        val fixed=invalid.bounded()
        assertNotSame(invalid,fixed)
        assertEquals(valid,fixed)
        assertSame(fixed,fixed.bounded())
    }
    @Test fun capsWorkAndFrameRate(){
        val c=WallpaperConfig(fps=1000,speed=999,intensity=999).bounded()
        assertEquals(30,c.fps);assertEquals(200,c.speed);assertEquals(100,c.intensity)
        assertEquals(24,WallpaperPolicy.primitives(c))
        assertEquals(34L,WallpaperPolicy.frameDelay(c))
        assertEquals(200L,WallpaperPolicy.frameDelay(WallpaperConfig(fps=-1)))
        assertEquals(0,WallpaperPolicy.primitives(WallpaperConfig(intensity=-20)))
    }
    @Test fun frameCadenceCompensatesWorkWithoutCatchUpBurst(){
        val c=WallpaperConfig(fps=20)
        assertEquals(50L,WallpaperPolicy.nextFrameDelay(c,0))
        assertEquals(38L,WallpaperPolicy.nextFrameDelay(c,12))
        assertEquals(8L,WallpaperPolicy.nextFrameDelay(c,49))
        assertEquals(50L,WallpaperPolicy.nextFrameDelay(c,50))
        assertEquals(50L,WallpaperPolicy.nextFrameDelay(c,Long.MAX_VALUE))
        assertEquals(50L,WallpaperPolicy.nextFrameDelay(c,-1))
        assertEquals(200L,WallpaperPolicy.nextFrameDelay(c.copy(fps=1),0))
        assertEquals(34L,WallpaperPolicy.nextFrameDelay(c.copy(fps=100),0))
    }
    @Test fun gifSelectionSuppressesUnusedSceneMediaAndAnimation(){
        for(media in listOf(false,true))for(loading in listOf(false,true))for(ready in listOf(false,true)){
            assertEquals(media&&!loading&&!ready,WallpaperPolicy.sceneMediaActive(media,loading,ready))
        }
        val c=WallpaperConfig()
        assertFalse(WallpaperPolicy.renderAnimated(c,true,false,true,null,true))
        assertTrue(WallpaperPolicy.renderAnimated(c,true,false,false,null,true))
        assertFalse(WallpaperPolicy.renderAnimated(c,true,false,false,false,true))
        assertTrue(WallpaperPolicy.renderAnimated(c,true,false,false,true,false))
        assertFalse(WallpaperPolicy.renderAnimated(c,true,true,false,true,true))
        assertFalse(WallpaperPolicy.renderAnimated(c,false,false,false,true,true))
        assertFalse(WallpaperPolicy.renderAnimated(c.copy(still=true),true,false,false,true,true))
    }
    @Test fun transientSurfaceRecoveryIsBounded(){
        assertNull(WallpaperPolicy.surfaceRetryDelay(0))
        assertEquals(100L,WallpaperPolicy.surfaceRetryDelay(1))
        assertEquals(250L,WallpaperPolicy.surfaceRetryDelay(2))
        assertEquals(500L,WallpaperPolicy.surfaceRetryDelay(3))
        assertNull(WallpaperPolicy.surfaceRetryDelay(4))
        assertNull(WallpaperPolicy.surfaceRetryDelay(Int.MAX_VALUE))
    }
    @Test fun timePhaseIsBoundedAndStatic(){
        assertEquals(0.0,WallpaperPolicy.phase(Long.MAX_VALUE,WallpaperConfig(still=true)),0.0)
        assertTrue(WallpaperPolicy.phase(Long.MAX_VALUE,WallpaperConfig()) in 0.0..360.0)
    }
}
