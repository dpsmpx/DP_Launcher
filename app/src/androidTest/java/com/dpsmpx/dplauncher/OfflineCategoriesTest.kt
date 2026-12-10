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
        val manifest=context.assets.open("category_manifest.json").bufferedReader().use{org.json.JSONObject(it.readText())}
        val file=java.io.File(context.noBackupFilesDir,"categories/categories-"+manifest.getString("sha256")+".sqlite")
        assertTrue(file.isFile)
        assertEquals(manifest.getLong("bytes"),file.length())
        android.database.sqlite.SQLiteDatabase.openDatabase(file.path,null,android.database.sqlite.SQLiteDatabase.OPEN_READONLY).use{db->
            db.rawQuery("SELECT count(*) FROM categories WHERE key='unknown'",null).use{cursor->
                assertTrue(cursor.moveToFirst());assertEquals(0,cursor.getInt(0))
            }
        }
        val modified=file.lastModified()
        OfflineCategories.open(context).use{assertNotNull(it.find("org.fdroid.fdroid"))}
        assertEquals(modified,file.lastModified())
        assertTrue(context.assets.open("category_sources.txt").bufferedReader().use{it.readText()}.contains("F-Droid"))
    }
}
