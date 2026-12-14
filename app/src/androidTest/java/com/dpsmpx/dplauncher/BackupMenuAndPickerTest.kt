// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Intent
import android.content.res.Configuration
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackupMenuAndPickerTest{
    @Test fun menuActionOrderMatchesExistingLocalizedOptions(){
        val expected=listOf(R.string.backup_export,R.string.backup_import,R.string.inventory_export,R.string.inventory_import,
            R.string.backup_recover,R.string.backup_encrypt_export,R.string.backup_share,R.string.backup_auto,
            R.string.backup_local,R.string.backup_external_copies,R.string.wallpaper_archive_export,R.string.wallpaper_archive_import,
            R.string.wallpaper_library_export,R.string.wallpaper_library_import)
        val actual=BackupMenuAction.values().map{it.label}
        assertEquals(expected,actual)
        assertEquals(14,actual.toSet().size)
        val base=InstrumentationRegistry.getInstrumentation().targetContext
        for(lang in listOf("en","ru")){
            val context=base.createConfigurationContext(Configuration(base.resources.configuration).apply{setLocale(Locale.forLanguageTag(lang))})
            assertTrue(actual.map{context.getString(it)}.all{it.isNotBlank()})
        }
    }
    @Test fun createDocumentsKeepNameAndMimeForAllInventoryFormats(){
        for(format in InventoryFormat.values()){
            val name="dp-launcher-apps."+format.extension
            val intent=DocumentPickerIntent.document(true,format.mime,name)
            assertEquals(Intent.ACTION_CREATE_DOCUMENT,intent.action)
            assertTrue(intent.hasCategory(Intent.CATEGORY_OPENABLE))
            assertEquals(format.mime,intent.type)
            assertEquals(name,intent.getStringExtra(Intent.EXTRA_TITLE))
        }
    }
    @Test fun openDocumentHasNoCreateTitleAndKeepsMime(){
        for(mime in listOf("*/*","application/zip","video/*","image/gif","image/*")){
            val intent=DocumentPickerIntent.document(false,mime,"unused")
            assertEquals(Intent.ACTION_OPEN_DOCUMENT,intent.action)
            assertTrue(intent.hasCategory(Intent.CATEGORY_OPENABLE))
            assertEquals(mime,intent.type)
            assertFalse(intent.hasExtra(Intent.EXTRA_TITLE))
        }
    }
    @Test fun treeRequestsBothAccessModesAndPersistableGrant(){
        val intent=DocumentPickerIntent.tree()
        assertEquals(Intent.ACTION_OPEN_DOCUMENT_TREE,intent.action)
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION,intent.flags)
        assertNull(intent.type)
        assertFalse(intent.hasExtra(Intent.EXTRA_TITLE))
    }
}
