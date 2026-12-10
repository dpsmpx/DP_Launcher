// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class InstalledHistoryTest{
    @Test fun bundledNotesMatchBuildAndExcludeFutureVersions(){
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val history=InstalledHistory(ctx)
        val bundle=history.bundled(69,"0.1.5-dev.69")
        assertEquals(69L,bundle.notes.last().code)
        assertTrue(bundle.notes.all{it.en.isNotEmpty()&&it.ru.isNotEmpty()})
        assertEquals(51L,bundle.floor)
        val previous=history.bundled(61,"0.1.4")
        assertEquals(61L,previous.notes.last().code)
        assertTrue(previous.notes.none{it.code>61})
        assertTrue(history.bundled(69,"0.0.0").notes.isEmpty())
        assertTrue(history.bundled(9999,"9.9.9").notes.isEmpty())
    }
    @Test fun selectedResourceLanguageMatchesRealConfiguration(){
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        for((tag,expected) in listOf("ru" to "Язык приложения","en" to "App language")){
            val config=android.content.res.Configuration(ctx.resources.configuration)
            config.setLocales(android.os.LocaleList.forLanguageTags(tag))
            val local=ctx.createConfigurationContext(config)
            assertEquals(expected,local.getString(R.string.app_language))
            assertEquals(tag,local.getString(R.string.language_code))
        }
    }
}
