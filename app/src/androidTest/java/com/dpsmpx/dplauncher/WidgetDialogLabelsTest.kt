// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.content.res.Configuration
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.*
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WidgetDialogLabelsTest{
    private fun context(language:String):Context{
        val base=InstrumentationRegistry.getInstrumentation().targetContext
        val config=Configuration(base.resources.configuration).apply{setLocale(Locale.forLanguageTag(language))}
        return base.createConfigurationContext(config)
    }
    @Test fun allHealthStatesHaveDistinctLabelsInBothLanguages(){
        for(lang in listOf("en","ru")){
            val c=context(lang)
            val labels=WidgetBindingHealth.values().map{c.getString(WidgetDialogLabels.health(it))}
            assertEquals(5,labels.toSet().size)
            assertTrue(labels.all{it.isNotBlank()})
            assertEquals(c.getString(R.string.widget_health_provider_changed),c.getString(WidgetDialogLabels.health(WidgetBindingHealth.PROVIDER_CHANGED)))
        }
    }
    @Test fun unavailableNamePreservesOptionalProviderIdentity(){
        for(lang in listOf("en","ru")){
            val c=context(lang)
            val state=c.getString(R.string.widget_health_not_owned)
            assertEquals(state,WidgetDialogLabels.unavailableName(c,null,WidgetBindingHealth.NOT_OWNED))
            assertEquals("pkg/.Widget · $state",WidgetDialogLabels.unavailableName(c,"pkg/.Widget",WidgetBindingHealth.NOT_OWNED))
        }
    }
    @Test fun widthAndPlacementFollowCurrentOrientation(){
        val record=WidgetRecord(7,160,false,portraitSlot=2,landscapeHalf=true)
        for(lang in listOf("en","ru")){
            val c=context(lang)
            assertEquals("Widget · "+c.getString(R.string.widget_full_width)+" · "+c.getString(R.string.widget_grid_requested),
                WidgetDialogLabels.binding(c,"Widget",record,Orientation.PORTRAIT))
            assertEquals("Widget · "+c.getString(R.string.widget_half_width),
                WidgetDialogLabels.binding(c,"Widget",record,Orientation.LANDSCAPE))
        }
    }
    @Test fun duplicateProviderLabelsKeepOriginalIndices(){
        val base=listOf("Clock (pkg)","Weather (pkg)","Clock (pkg)")
        val labels=WidgetDialogLabels.disambiguate(base,listOf(".First",".Weather",".Second"))
        assertEquals(listOf("Clock (pkg) · .First","Weather (pkg)","Clock (pkg) · .Second"),labels)
        assertEquals(emptyList<String>(),WidgetDialogLabels.disambiguate(emptyList(),emptyList()))
    }
}
