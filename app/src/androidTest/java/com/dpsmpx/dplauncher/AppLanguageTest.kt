// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppLanguageTest{
    @Test fun explicitLanguagesAndSystemFallbackOnLegacyAndroid(){
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        if(Build.VERSION.SDK_INT>=33)return // native per-app locale switch recreates activities; physical QA separately
        val old=AppLanguage.selected(ctx)
        try{
            AppLanguage.set(ctx,"ru")
            assertEquals("ru",AppLanguage.selected(ctx))
            assertEquals("ru",AppLanguage.resolved(ctx))
            assertEquals("Язык приложения",AppLanguage.text(ctx,R.string.app_language))
            AppLanguage.set(ctx,"en")
            assertEquals("en",AppLanguage.resolved(ctx))
            assertEquals("App language",AppLanguage.text(ctx,R.string.app_language))
            AppLanguage.set(ctx,"system")
            assertEquals("system",AppLanguage.selected(ctx))
            assertTrue(AppLanguage.resolved(ctx) in listOf("en","ru"))
        }finally{AppLanguage.set(ctx,old)}
    }
}
