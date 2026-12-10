package com.dpsmpx.dplauncher

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OfflineCategoriesTest {
    @Test fun bundledDatabaseOpensAndMatchesExactPackage(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        OfflineCategories.open(context).use { db->
            assertNotNull(db.find("org.fdroid.fdroid"))
            assertNull(db.find("org.fdroid.fdroid.not.a.real.package"))
            assertEquals(db.find("org.fdroid.fdroid"),db.find("org.fdroid.fdroid"))
        }
        assertTrue(context.assets.open("category_sources.txt").bufferedReader().use{it.readText()}.contains("F-Droid"))
    }
}
