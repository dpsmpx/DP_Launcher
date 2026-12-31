// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class WallpaperScriptDraftTest{
    @Test fun blankTitleTakesPrecedenceOverInvalidSource(){
        assertSame(WallpaperScriptDraft.BlankName,WallpaperScriptDraft.validate(" \t\n ","not a script"))
    }
    @Test fun invalidDslPreservesParserError(){
        val source="DPW 1\nbackground #000000 #ffffff\nunknown"
        val expected=runCatching{WallpaperDsl.parse(source)}.exceptionOrNull()
        assertNotNull(expected)
        val result=WallpaperScriptDraft.validate("Draft",source) as WallpaperScriptDraft.InvalidSource
        assertEquals(expected?.message,result.message)
    }
    @Test fun validDraftTrimsOnlyTitleAndKeepsExactSource(){
        val source="\n"+WallpaperDsl.EXAMPLE+"\n"
        val result=WallpaperScriptDraft.validate("  My script  ",source) as WallpaperScriptDraft.Ready
        assertEquals("My script",result.title)
        assertEquals(source,result.source)
        assertEquals(WallpaperDsl.parse(source),result.scene)
    }
    @Test fun savedSourceOverridesPresetAndExamplesRemainValid(){
        for(preset in WallpaperPreset.values()){
            assertEquals("saved source",WallpaperScriptDraft.initialSource("saved source",preset))
            val expected=when(preset){
                WallpaperPreset.MATRIX_DATA->WallpaperDsl.MATRIX_DATA_EXAMPLE
                WallpaperPreset.ISOLINES->WallpaperDsl.ISOLINES_EXAMPLE
                else->WallpaperDsl.EXAMPLE
            }
            assertEquals(expected,WallpaperScriptDraft.initialSource(null,preset))
        }
        assertEquals("",WallpaperScriptDraft.initialSource("",WallpaperPreset.MATRIX_DATA))
        val examples=WallpaperScriptDraft.examples.toMap()
        assertEquals(WallpaperDsl.MATRIX_EXAMPLE,examples[WallpaperPreset.MATRIX])
        assertEquals(WallpaperDsl.MATRIX_DATA_EXAMPLE,examples[WallpaperPreset.MATRIX_DATA])
        assertEquals(WallpaperDsl.ISOLINES_EXAMPLE,examples[WallpaperPreset.ISOLINES])
        for((preset,source) in examples){
            val scene=WallpaperDsl.parse(source)
            if(preset==WallpaperPreset.ISOLINES)assertNotNull(scene.contour) else assertTrue(scene.matrix)
        }
    }
    @Test fun saveOnlyReactivatesPreviouslyActiveScript(){
        assertFalse(WallpaperScriptDraft.shouldActivate(false,false))
        assertTrue(WallpaperScriptDraft.shouldActivate(false,true))
        assertTrue(WallpaperScriptDraft.shouldActivate(true,false))
        assertTrue(WallpaperScriptDraft.shouldActivate(true,true))
    }
}
