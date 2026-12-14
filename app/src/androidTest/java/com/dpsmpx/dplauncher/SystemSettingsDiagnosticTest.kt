// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.*
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SystemSettingsDiagnosticTest{
    private fun context(language:String):Context{
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val cfg=Configuration(ctx.resources.configuration)
        cfg.setLocales(LocaleList(Locale.forLanguageTag(language)))
        return ctx.createConfigurationContext(cfg)
    }
    private fun snapshot()=PerformanceDiagnostic(7,12.5,4,3,null,null,null,null,null,null,null,null,null,
        null,2,CacheDiagnostic(5,6,7),CacheDiagnostic(2,3,4),8,9,null)
    @Test fun pendingScanDoesNotDiscloseOldCounts(){
        for(lang in listOf("ru","en")){
            val ctx=context(lang)
            val state=ProfileScanSummary(ProfileScanState.READY,true,true,listOf(ProfileScanState.READY))
            assertEquals(ctx.getString(R.string.profile_scan_pending),SettingsDiagnosticText.profile(ctx,state,false,true))
        }
    }
    @Test fun secondaryDisabledHidesCountsAndErrors(){
        val ctx=context("en")
        val state=ProfileScanSummary(ProfileScanState.LOCKED,true,true,listOf(ProfileScanState.READY))
        val expected=ctx.getString(R.string.profile_personal_status,ctx.getString(R.string.profile_state_paused))+"\n\n"+ctx.getString(R.string.profile_secondary_off)
        assertEquals(expected,SettingsDiagnosticText.profile(ctx,state,true,false))
    }
    @Test fun profileCountsAndErrorsAreLocalized(){
        val state=ProfileScanSummary(ProfileScanState.EMPTY,true,true,listOf(ProfileScanState.READY,ProfileScanState.EMPTY,ProfileScanState.QUIET,ProfileScanState.LOCKED,ProfileScanState.UNAVAILABLE))
        for(lang in listOf("ru","en")){
            val ctx=context(lang)
            val expected=ctx.getString(R.string.profile_personal_status,ctx.getString(R.string.profile_state_empty))+"\n\n"+
                ctx.getString(R.string.profile_secondary_counts,2,2,1)+"\n"+ctx.getString(R.string.profile_enumeration_failed)
            assertEquals(expected,SettingsDiagnosticText.profile(ctx,state,true,true))
        }
    }
    @Test fun cacheResetDeltasNeverGoNegative(){
        assertEquals(CacheDiagnostic(4,0,0),CacheDiagnostic.from(4,1,2,10,20))
        assertEquals(CacheDiagnostic(4,5,7),CacheDiagnostic.from(4,15,27,10,20))
    }
    @Test fun missingSamplesRemainUnknownAndReportOrderIsStable(){
        for(lang in listOf("ru","en")){
            val ctx=context(lang)
            val rows=SettingsDiagnosticText.performance(ctx,snapshot())
            assertEquals(19,rows.size)
            assertEquals(ctx.getString(R.string.performance_catalog,7),rows.first())
            assertEquals(ctx.getString(R.string.performance_render)+": —",rows[3])
            assertEquals(ctx.getString(R.string.performance_wallpaper_fps)+": —",rows[7])
            assertEquals(ctx.getString(R.string.performance_first_ready)+": —",rows[17])
            assertEquals(ctx.getString(R.string.performance_note),rows.last())
        }
    }
    @Test fun populatedSamplesAndUnavailableCategoryRemainExplicit(){
        val ctx=context("ru")
        val d=snapshot().copy(render=PerfSamples.Summary(4,5,6,7),category=CategoryDiagnostic(20,2,1,false),firstReadyMs=42)
        val rows=SettingsDiagnosticText.performance(ctx,d)
        assertEquals(ctx.getString(R.string.performance_render)+": "+ctx.getString(R.string.performance_sample,4,5L,6L,7L),rows[3])
        assertEquals(ctx.getString(R.string.performance_category_queries,20,2,1)+" · "+ctx.getString(R.string.performance_category_unavailable),rows[11])
        assertEquals(ctx.getString(R.string.performance_first_ready)+": 42 ms",rows[17])
    }
    @Test fun languageOrderAndInvalidOrUnchangedChoice(){
        for(lang in listOf("ru","en")){
            val ctx=context(lang)
            assertArrayEquals(arrayOf(ctx.getString(R.string.language_system),"Русский","English"),SettingsDiagnosticText.languageLabels(ctx))
        }
        assertEquals("ru",SettingsDiagnosticText.languageChoice(1,"en"))
        assertEquals("system",SettingsDiagnosticText.languageChoice(0,"ru"))
        assertNull(SettingsDiagnosticText.languageChoice(2,"en"))
        assertNull(SettingsDiagnosticText.languageChoice(-1,"en"))
        assertNull(SettingsDiagnosticText.languageChoice(3,"en"))
    }
}
