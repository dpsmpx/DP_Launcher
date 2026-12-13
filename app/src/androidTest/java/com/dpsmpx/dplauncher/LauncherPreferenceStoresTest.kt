// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.LaunchStat
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LauncherPreferenceStoresTest{
    private fun withPrefs(block:(android.content.SharedPreferences)->Unit){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val name="qa_preference_stores_"+java.util.UUID.randomUUID()
        val prefs=context.getSharedPreferences(name,Context.MODE_PRIVATE)
        try{block(prefs)}finally{context.deleteSharedPreferences(name)}
    }
    @Test fun usagePersistenceValidationAndClockRollback()=withPrefs{prefs->
        var now=100L
        val store=LauncherUsageStore(prefs){now}
        prefs.edit().putString("launchStats","""{"app:a":{"count":9223372036854775807,"last":200},"bad":{"count":1,"last":0}}""").commit()
        assertEquals(mapOf("app:a" to LaunchStat(Long.MAX_VALUE,200)),store.localStats())
        store.recordLaunch("app:a")
        assertEquals(LaunchStat(Long.MAX_VALUE,200),store.localStats()["app:a"])
        store.recordLaunch("app:b")
        assertEquals(LaunchStat(1,100),LauncherUsageStore(prefs).localStats()["app:b"])
        now=0L
        store.recordLaunch("app:c")
        assertFalse(store.localStats().containsKey("app:c"))
        prefs.edit().remove("launchStats").commit()
        assertTrue(store.localStats().isEmpty())
    }
    @Test fun observationsRetainFirstSeenAndRemoveMissingIds()=withPrefs{prefs->
        var now=100L
        val store=LauncherUsageStore(prefs){now}
        store.recordObserved(setOf("app:a","app:b"))
        now=200L
        store.recordObserved(setOf("app:b","app:c"))
        assertEquals(mapOf("app:b" to 100L,"app:c" to 200L),store.observed())
        store.clearCaches()
        assertEquals(store.observed(),LauncherUsageStore(prefs).observed())
        prefs.edit().putString("observed","{").commit()
        assertTrue(store.observed().isEmpty())
    }
    @Test fun aliasesAndHistoryPreserveSchemaAndExternalEdits()=withPrefs{prefs->
        val store=LauncherSearchStore(prefs)
        store.saveAliases(mapOf("app:a" to listOf("Камера",""),"folder:a" to listOf("excluded")))
        assertEquals(mapOf("app:a" to listOf("Камера")),store.aliases())
        assertSame(store.aliases(),store.aliases())
        for(i in 0..35)store.remember("query$i")
        assertEquals(30,store.history().size)
        store.remember("query10")
        store.remember("  ")
        assertEquals("query10",store.history().first())
        assertEquals(1,store.history().count{it=="query10"})
        assertEquals(store.history(),LauncherSearchStore(prefs).history())
        store.clearCaches()
        prefs.edit().putString("aliases","{").putString("history","[").commit()
        assertTrue(store.aliases().isEmpty())
        assertTrue(store.history().isEmpty())
    }
}
