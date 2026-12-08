// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test
class WallpaperDslTest{
    @Test fun matrixDataPresetHasOrderedClockDateNotificationsAndAlarm(){
        val scene=WallpaperDsl.parse(WallpaperDsl.MATRIX_DATA_EXAMPLE)
        assertTrue(scene.matrix)
        val fields=scene.values.associateBy{it.source}
        assertEquals(7,fields.size)
        val clock=fields.getValue(SceneValueSource.TIME_SECONDS)
        val date=fields.getValue(SceneValueSource.DATE)
        val notifications=fields.getValue(SceneValueSource.NOTIFICATIONS)
        val alarm=fields.getValue(SceneValueSource.NEXT_ALARM)
        assertTrue(clock.y<date.y&&date.y<notifications.y&&notifications.y<alarm.y)
        assertTrue(clock.style.size!!>date.style.size!!)
        assertTrue(fields.getValue(SceneValueSource.BATTERY).y<clock.y)
        assertEquals(6,notifications.rows)
        assertEquals(0,WallpaperPolicy.tintColor(0x202a34,0) ushr 24)
        assertEquals(255,WallpaperPolicy.tintColor(0x202a34,100) ushr 24)
    }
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
    @Test fun waveformsArePeriodicAndBounded(){
        for(wave in SceneWave.values()){
            for(i in -100..100){
                val t=i/17.0
                assertTrue(wave.evaluate(t) in -1f..1f)
                assertEquals(wave.evaluate(t),wave.evaluate(t+5),0.0001f)
            }
            assertEquals(0f,wave.evaluate(Double.NaN),0f)
        }
        assertEquals(0f,SceneWave.SIN.evaluate(0.0),0.0001f)
        assertEquals(1f,SceneWave.COS.evaluate(0.0),0.0001f)
        assertEquals(-1f,SceneWave.TRIANGLE.evaluate(0.0),0.0001f)
        assertEquals(1f,SceneWave.TRIANGLE.evaluate(.5),0.0001f)
        assertEquals(0f,SceneWave.SAW.evaluate(.5),0.0001f)
    }
    @Test fun legacyMotionAndNamedFunctions(){
        val prefix="DPW 1\nbackground #000000 #ffffff\n"
        val command="circle .5 .5 .1 #ffffff .1 .2 4"
        val legacy=WallpaperDsl.parse(prefix+command).shapes.single()
        assertEquals(1f,legacy.offset(1.0),0.0001f)
        for(w in listOf("sin","cos","triangle","saw"))
            assertTrue(WallpaperDsl.parse(prefix+command+" "+w).animated)
        assertTrue(runCatching{WallpaperDsl.parse(prefix+command+" tan")}.isFailure)
        assertTrue(runCatching{WallpaperDsl.parse(prefix+"circle .5 .5 .1 #ffffff sin")}.isFailure)
    }
    @Test fun particlePhasesAndStaticMode(){
        val prefix="DPW 1\nbackground #000000 #ffffff\n"
        val command="particles 4 .5 .5 .01 #ffffff .3 .2 4"
        val scene=WallpaperDsl.parse(prefix+command)
        assertEquals(scene,WallpaperDsl.parse(prefix+command))
        assertEquals(4,scene.shapes.size);assertTrue(scene.animated)
        assertEquals(0f,scene.shapes[0].offset(0.0),0.0001f)
        assertEquals(1f,scene.shapes[0].offsetY(0.0),0.0001f)
        assertEquals(1f,scene.shapes[1].offset(0.0),0.0001f)
        assertFalse(WallpaperDsl.parse(prefix+"particles 4 .5 .5 .01 #ffffff 0 0 4").animated)
    }
    @Test fun particleBudgetAndErrors(){
        val prefix="DPW 1\nbackground #000000 #ffffff\n"
        val command="particles 32 .5 .5 .01 #ffffff .3 .2 4\n"
        assertEquals(WallpaperDsl.MAX_DRAWABLES,WallpaperDsl.parse(prefix+command.repeat(2)).shapes.size)
        assertTrue(runCatching{WallpaperDsl.parse(prefix+command.repeat(2)+"circle .5 .5 .1 #ffffff")}.isFailure)
        assertTrue(runCatching{WallpaperDsl.parse(prefix+"circle .5 .5 .1 #ffffff\n"+command.repeat(2))}.isFailure)
        for(n in listOf("0","33","999","-1","1.5"))
            assertTrue(runCatching{WallpaperDsl.parse(prefix+"particles "+n+" .5 .5 .01 #ffffff .3 .2 4")}.isFailure)
        assertTrue(runCatching{WallpaperDsl.parse(prefix+command.replace(" 4\n"," 0\n"))}.isFailure)
        assertTrue(runCatching{WallpaperDsl.parse(prefix+command.replace(" 4\n"," 4 random\n"))}.isFailure)
        val error=runCatching{WallpaperDsl.parse(prefix+"// comment\n\ninvalid")}.exceptionOrNull()
        assertEquals("Invalid command at line 5",error?.message)
    }
    @Test fun imageSlotsAndMotionAreBounded(){
        val prefix="DPW 1\nbackground #000000 #ffffff\n"
        val command="image 2 .5 .5 .4 .3 .75 .1 .2 4 cos"
        val scene=WallpaperDsl.parse(prefix+command)
        assertEquals(setOf(2),scene.imageSlots)
        assertEquals(SceneShape.IMAGE,scene.shapes.single().shape)
        assertEquals(191,scene.shapes.single().color ushr 24)
        assertTrue(scene.animated)
        for(bad in listOf("image 0 .5 .5 .4 .3 1","image 5 .5 .5 .4 .3 1","image ../a .5 .5 .4 .3 1","image 1 .5 .5 .4 .3 2","image 1 .5 .5 .4 .3 1 0 0 0"))
            assertTrue(bad,runCatching{WallpaperDsl.parse(prefix+bad)}.isFailure)
    }
    @Test fun boundsSourceAndPrimitiveCount(){
        val prefix="DPW 1\nbackground #000000 #ffffff\n"
        val command="circle .5 .5 .1 #ffffff\n"
        assertEquals(24,WallpaperDsl.parse(prefix+command.repeat(24)).shapes.size)
        assertTrue(runCatching{WallpaperDsl.parse(prefix+command.repeat(25))}.isFailure)
        assertTrue(runCatching{WallpaperDsl.parse(prefix+" ".repeat(WallpaperDsl.MAX_CHARS))}.isFailure)
    }
}
