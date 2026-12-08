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
