// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test
class WallpaperDslTest{
    @Test fun exampleParsesAndAnimates(){
        val scene=WallpaperDsl.parse(WallpaperDsl.EXAMPLE)
        assertEquals(2,scene.shapes.size);assertTrue(scene.animated)
        assertEquals(SceneShape.CIRCLE,scene.shapes[0].shape)
        assertEquals(1f,scene.shapes[0].offset(2.0),0.0001f)
    }
    @Test fun staticAndOpaqueBackground(){
        val scene=WallpaperDsl.parse("DPW 1\nbackground #123456 #ffffff\n// comment\ncircle .5 .5 .1 #80ffffff")
        assertFalse(scene.animated);assertEquals(255,scene.startColor ushr 24)
        assertEquals(128,scene.shapes[0].color ushr 24)
    }
    @Test fun rejectsUnknownAndInvalidCommands(){
        val prefix="DPW 1\nbackground #000000 #ffffff\n"
        for(command in listOf("exec shell","circle NaN .5 .1 #ffffff","circle 1e-3 .5 .1 #ffffff","rect .5 .5 0 .1 #ffffff","circle .5 .5 .1 #ffffff 0 0 0","circle .5 .5 .1 #ffffff 0 0","circle .5 .5 .1 #gggggg","circle .5 .5 .1 #ffffff 2 0 4"))
            assertTrue(command,runCatching{WallpaperDsl.parse(prefix+command)}.isFailure)
        assertTrue(runCatching{WallpaperDsl.parse("DPW 2\nbackground #000000 #ffffff")}.isFailure)
        assertTrue(runCatching{WallpaperDsl.parse("DPW 1\nbackground #00000000 #ffffff")}.isFailure)
    }
    @Test fun ellipseUsesBoundedRectangleGeometry(){
        val scene=WallpaperDsl.parse("DPW 1\nbackground #000000 #ffffff\nellipse .5 .5 .3 .2 #ffffff")
        assertEquals(SceneShape.ELLIPSE,scene.shapes.single().shape)
        assertEquals(.3f,scene.shapes.single().w,0.0001f)
        assertEquals(.2f,scene.shapes.single().h,0.0001f)
    }
    @Test fun boundsSourceAndPrimitiveCount(){
        val prefix="DPW 1\nbackground #000000 #ffffff\n"
        val command="circle .5 .5 .1 #ffffff\n"
        assertEquals(24,WallpaperDsl.parse(prefix+command.repeat(24)).shapes.size)
        assertTrue(runCatching{WallpaperDsl.parse(prefix+command.repeat(25))}.isFailure)
        assertTrue(runCatching{WallpaperDsl.parse(prefix+" ".repeat(WallpaperDsl.MAX_CHARS))}.isFailure)
    }
}
