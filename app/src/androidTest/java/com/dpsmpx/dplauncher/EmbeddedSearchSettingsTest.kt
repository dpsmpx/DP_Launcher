// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.content.SharedPreferences
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EmbeddedSearchSettingsTest{
    private fun withSettings(block:(EmbeddedSearchSettings,SharedPreferences)->Unit){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val name="qa_embedded_settings_"+java.util.UUID.randomUUID()
        val prefs=context.getSharedPreferences(name,Context.MODE_PRIVATE)
        try{block(EmbeddedSearchSettings(context,prefs),prefs)}finally{context.deleteSharedPreferences(name)}
    }
    @Test fun defaultsAndMalformedTypesAreSafe()=withSettings{settings,prefs->
        assertNull(settings.embeddedEndpoint())
        assertEquals(EmbeddedSearchOptions.DEFAULT,settings.embeddedOptions())
        assertTrue(prefs.edit().putInt("embeddedWebEndpoint",1).putBoolean("embeddedWebPeriod",true)
            .putString("embeddedWebSafeSearch","invalid").putLong("embeddedWebCategory",7L).commit())
        assertNull(settings.embeddedEndpoint())
        assertEquals(EmbeddedSearchOptions.DEFAULT,settings.embeddedOptions())
    }
    @Test fun visibilityDefaultsToConfiguredAndKeepsServerAndFilters()=withSettings{settings,prefs->
        assertFalse(settings.visibleInSearch())
        val endpoint="https://search.example.org/search"
        val options=EmbeddedSearchOptions(EmbeddedPeriod.DAY,EmbeddedSafeSearch.STRICT,EmbeddedCategory.NEWS)
        settings.storeEmbeddedOptions(prefs.edit().putString("embeddedWebEndpoint",endpoint),options).apply()
        assertTrue(settings.visibleInSearch())
        settings.setVisibleInSearch(false)
        assertFalse(settings.visibleInSearch())
        assertEquals(endpoint,settings.embeddedEndpoint())
        assertEquals(options,settings.embeddedOptions())
        settings.setVisibleInSearch(true)
        assertTrue(settings.visibleInSearch())
        assertEquals(options,settings.embeddedOptions())
    }
    @Test fun existingKeysAndEndpointArePersistedTogether()=withSettings{settings,prefs->
        val options=EmbeddedSearchOptions(EmbeddedPeriod.MONTH,EmbeddedSafeSearch.STRICT,EmbeddedCategory.NEWS)
        val endpoint=EmbeddedSearchPolicy.endpoint("https://search.example.org")!!
        assertTrue(settings.storeEmbeddedOptions(prefs.edit().putString("embeddedWebEndpoint",endpoint),options).commit())
        assertEquals(endpoint,settings.embeddedEndpoint())
        assertEquals(options,settings.embeddedOptions())
        assertEquals("MONTH",prefs.getString("embeddedWebPeriod",null))
        assertEquals("STRICT",prefs.getString("embeddedWebSafeSearch",null))
        assertEquals("NEWS",prefs.getString("embeddedWebCategory",null))
    }
    @Test fun filterSaveDoesNotChangeEndpointOrUnrelatedPrefs()=withSettings{settings,prefs->
        val endpoint=EmbeddedSearchPolicy.endpoint("https://search.example.org")!!
        assertTrue(prefs.edit().putString("embeddedWebEndpoint",endpoint).putBoolean("web",false).commit())
        settings.saveOptions(EmbeddedSearchOptions(EmbeddedPeriod.DAY,EmbeddedSafeSearch.OFF,EmbeddedCategory.IMAGES))
        assertEquals(EmbeddedPeriod.DAY,settings.embeddedOptions().period)
        settings.saveOptions(EmbeddedSearchOptions.DEFAULT)
        assertEquals(EmbeddedSearchOptions.DEFAULT,settings.embeddedOptions())
        assertEquals(endpoint,settings.embeddedEndpoint())
        assertFalse(prefs.getBoolean("web",true))
        assertTrue(prefs.edit().remove("embeddedWebEndpoint").commit())
        assertNull(settings.embeddedEndpoint())
    }
    @Test fun labelsUseLocalizedResourcesForEveryOption()=withSettings{settings,_->
        for(period in EmbeddedPeriod.entries)assertTrue(settings.embeddedPeriodLabel(period).isNotBlank())
        for(safe in EmbeddedSafeSearch.entries)assertTrue(settings.embeddedSafeLabel(safe).isNotBlank())
        for(category in EmbeddedCategory.entries)assertTrue(settings.embeddedCategoryLabel(category).isNotBlank())
    }
}
