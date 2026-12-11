// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.PhoneHit
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SearchHiddenTest{
    @Test fun cachedExclusionsTrackExternalEditsAndAreImmutable(){
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val prefs=ctx.getSharedPreferences("search_hidden_results",Context.MODE_PRIVATE)
        val old=prefs.getString("items",null)
        val hidden=SearchHidden(ctx)
        try{
            hidden.clear()
            assertTrue(hidden.hide("app:app:one","One"))
            val snapshot=hidden.entries()
            val exclusions=hidden.exclusions()
            assertSame(exclusions,hidden.exclusions())
            assertTrue(exclusions.contains("app:"){"app:app:one"})
            assertSame(snapshot,hidden.entries())
            assertTrue(hidden.hide("app:app:one","One"))
            hidden.restoreAll(setOf("missing"))
            assertSame(snapshot,hidden.entries())
            assertTrue(runCatching{(snapshot as MutableMap<String,String>).clear()}.isFailure)
            assertFalse(hidden.hide("app:"+"x".repeat(1024),"Too long"))
            assertTrue(prefs.edit().putString("items","{\"app:app:two\":\"Two\"}").commit())
            val replaced=hidden.entries()
            assertEquals(mapOf("app:app:two" to "Two"),replaced)
            assertEquals(mapOf("app:app:one" to "One"),snapshot)
            val nextExclusions=hidden.exclusions()
            assertNotSame(exclusions,nextExclusions)
            assertFalse(nextExclusions.contains("app:"){"app:app:one"})
            assertTrue(nextExclusions.contains("app:"){"app:app:two"})
            assertTrue("In-flight contact worker retains its immutable snapshot",exclusions.contains("app:"){"app:app:one"})
            hidden.clearCache()
            assertNotSame(nextExclusions,hidden.exclusions())
            assertEquals(replaced,hidden.entries())
            assertNotSame(replaced,hidden.entries())
            assertTrue(prefs.edit().putString("items","broken").commit())
            assertTrue(hidden.entries().isEmpty())
            hidden.restoreAll(setOf("missing"))
            assertEquals("broken",prefs.getString("items",null))
        }finally{
            if(old==null)prefs.edit().remove("items").commit() else prefs.edit().putString("items",old).commit()
        }
    }
    @Test fun persistedExclusionsAreIndependentOfWorkspaceAndRestorable(){
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val prefs=ctx.getSharedPreferences("search_hidden_results",Context.MODE_PRIVATE)
        val old=prefs.getString("items",null)
        val hidden=SearchHidden(ctx)
        try{
            hidden.clear()
            assertFalse(hidden.hide(SearchHidden.app("folder:legacy"),"Old folder"))
            assertFalse(hidden.hide(SearchHidden.app("system:new"),"New"))
            val app=SearchHidden.app("app:example.test")
            val contact=SearchHidden.contact(PhoneHit("Demo","+1 202 555 0100"))
            assertEquals(contact,SearchHidden.contact(PhoneHit("Demo","+12025550100")))
            assertNotEquals(contact,SearchHidden.contact(PhoneHit("Other","+12025550100")))
            assertNotEquals(SearchHidden.history("same"),SearchHidden.web("same"))
            assertTrue(hidden.hide(app,"Example"))
            assertTrue(hidden.hide(contact,"Demo"))
            assertTrue(hidden.hide(SearchHidden.web("https://example.test/"),"Web"))
            assertEquals(3,SearchHidden(ctx).entries().size)
            assertFalse(prefs.getString("items","").orEmpty().contains("12025550100"))
            hidden.restore(app)
            assertFalse(SearchHidden(ctx).entries().containsKey(app))
            assertTrue(SearchHidden(ctx).entries().containsKey(contact))
            val web=SearchHidden.web("https://example.test/")
            val items=hidden.entries()
            assertEquals(listOf(contact),SearchHidden.filtered(items,"demo","contact:").map{it.key})
            assertEquals(listOf(web),SearchHidden.filtered(items,"","web:").map{it.key})
            assertTrue(SearchHidden.filtered(items,"nonexistent","").isEmpty())
            hidden.restoreAll(setOf(contact,web,"missing"))
            assertTrue(SearchHidden(ctx).entries().isEmpty())
            hidden.clear()
            assertTrue(SearchHidden(ctx).entries().isEmpty())
        }finally{
            if(old==null)prefs.edit().remove("items").commit() else prefs.edit().putString("items",old).commit()
        }
    }
}
