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
    @Test fun capsWorkAndFrameRate(){
        val c=WallpaperConfig(fps=1000,speed=999,intensity=999).bounded()
        assertEquals(30,c.fps);assertEquals(200,c.speed);assertEquals(100,c.intensity)
        assertEquals(24,WallpaperPolicy.primitives(c))
        assertEquals(34L,WallpaperPolicy.frameDelay(c))
        assertEquals(200L,WallpaperPolicy.frameDelay(WallpaperConfig(fps=-1)))
        assertEquals(0,WallpaperPolicy.primitives(WallpaperConfig(intensity=-20)))
    }
    @Test fun timePhaseIsBoundedAndStatic(){
        assertEquals(0.0,WallpaperPolicy.phase(Long.MAX_VALUE,WallpaperConfig(still=true)),0.0)
        assertTrue(WallpaperPolicy.phase(Long.MAX_VALUE,WallpaperConfig()) in 0.0..360.0)
    }
}
