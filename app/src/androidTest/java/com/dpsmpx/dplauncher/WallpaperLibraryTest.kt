// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.WallpaperDsl
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WallpaperLibraryTest{
    @Test fun identicalSourcesKeepSeparateActiveIdentity(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val library=WallpaperLibrary(context)
        val prefs=DpWallpaperSettings.prefs(context)
        val keys=setOf("dpWallpaperDsl",WallpaperLibrary.ACTIVE_SCRIPT,"dpWallpaperInside",GifWallpaperStore.KEY,"dpWallpaperSolid")
        val previous=prefs.all.filterKeys{it in keys}
        val first=library.saveScript(null,"QA identity A",WallpaperDsl.EXAMPLE)
        val copy=library.duplicateScript(first.id,"QA identity B")
        try{
            assertTrue(library.activate(first))
            assertEquals(first.id,library.captureActiveScript()?.id)
            assertTrue(library.deactivate(copy.id))
            assertEquals(first.id,library.activeScript()?.id)
            assertTrue(library.activate(copy))
            assertEquals(copy.id,library.captureActiveScript()?.id)
            assertTrue(library.deactivate(first.id))
            assertEquals(copy.id,library.activeScript()?.id)
            assertTrue(library.deactivate(copy.id))
            assertNull(library.activeScript())
            assertFalse(prefs.contains("dpWallpaperDsl"))
        }finally{
            val editor=prefs.edit()
            keys.forEach{editor.remove(it)}
            previous.forEach{(key,value)->when(value){
                is String->editor.putString(key,value)
                is Boolean->editor.putBoolean(key,value)
                else->Unit
            }}
            editor.commit()
            library.deleteScript(first.id);library.deleteScript(copy.id)
        }
    }

    @Test fun namedScriptsSurviveNewInstanceAndEdit(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val library=WallpaperLibrary(context)
        val first=library.saveScript(null,"QA first",WallpaperDsl.EXAMPLE)
        val second=library.saveScript(null,"QA second",WallpaperDsl.MATRIX_DATA_EXAMPLE)
        try{
            val reopened=WallpaperLibrary(context)
            assertEquals(first,reopened.scripts().single{it.id==first.id})
            assertEquals(second,reopened.scripts().single{it.id==second.id})
            val edited=reopened.saveScript(first.id,"QA edited",WallpaperDsl.MATRIX_EXAMPLE)
            assertEquals(first.id,edited.id)
            assertEquals(edited,library.scripts().single{it.id==first.id})
            assertEquals(second,library.scripts().single{it.id==second.id})
            assertTrue(runCatching{reopened.saveScript(first.id,"QA invalid","invalid")}.isFailure)
            assertEquals(edited,library.scripts().single{it.id==first.id})
            val duplicate=reopened.duplicateScript(first.id,"QA copy")
            try{
                assertNotEquals(first.id,duplicate.id)
                assertEquals(edited.source,duplicate.source)
                assertEquals("QA copy",duplicate.name)
            }finally{library.deleteScript(duplicate.id)}
        }finally{
            library.deleteScript(first.id);library.deleteScript(second.id)
        }
    }
}
