// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.res.Configuration
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale

@RunWith(AndroidJUnit4::class)
class WorkspaceDialogChoicesTest{
    @Test fun desktopActionsRespectLockAndRoot(){
        val common=listOf(WorkspaceMenuAction.SETTINGS,WorkspaceMenuAction.WALLPAPER)
        assertEquals(common,WorkspaceMenuAction.available(true,true,true))
        assertEquals(common,WorkspaceMenuAction.available(false,true,true))
        assertEquals(common+listOf(WorkspaceMenuAction.CREATE_FOLDER,WorkspaceMenuAction.SORT,WorkspaceMenuAction.WIDGETS),
            WorkspaceMenuAction.available(true,false,true))
        assertEquals(common,WorkspaceMenuAction.available(false,false,false))
        assertEquals(common+WorkspaceMenuAction.EXTRACT,WorkspaceMenuAction.available(false,false,true))
    }
    @Test fun folderAppearanceOptionalActionsNeverShareAnIndex(){
        val common=listOf(FolderAppearanceAction.COLOR,FolderAppearanceAction.APP_ICON,FolderAppearanceAction.MODES,FolderAppearanceAction.SYMBOL)
        assertEquals(common,FolderAppearanceAction.available(false,false))
        assertEquals(common+FolderAppearanceAction.EXTRACT,FolderAppearanceAction.available(true,false))
        assertEquals(common+FolderAppearanceAction.PANEL,FolderAppearanceAction.available(false,true))
        assertEquals(common+listOf(FolderAppearanceAction.EXTRACT,FolderAppearanceAction.PANEL),FolderAppearanceAction.available(true,true))
    }
    @Test fun panelChoicesStayWithinGridFromAnchor(){
        assertEquals(FolderPanelChoices(listOf(1,2),listOf(1,2,3)),FolderPanelChoices.at(5,4,8))
        assertEquals(FolderPanelChoices(listOf(1),listOf(1)),FolderPanelChoices.at(5,4,19))
        assertEquals(FolderPanelChoices((1..100).toList(),(1..12).toList()),FolderPanelChoices.at(200,100,0))
    }
    @Test fun invalidAnchorDoesNotExposeResizeChoices(){
        val empty=FolderPanelChoices(emptyList(),emptyList())
        assertEquals(empty,FolderPanelChoices.at(0,4,0))
        assertEquals(empty,FolderPanelChoices.at(5,0,0))
        assertEquals(empty,FolderPanelChoices.at(5,4,-1))
        assertEquals(empty,FolderPanelChoices.at(5,4,20))
        assertEquals(1,FolderPanelChoices.selectedIndex(listOf(1,2,3),2))
        assertEquals(0,FolderPanelChoices.selectedIndex(listOf(1,2,3),4))
    }
    @Test fun allActionsHaveBilingualLabels(){
        val base=InstrumentationRegistry.getInstrumentation().targetContext
        val ids=WorkspaceMenuAction.values().map{it.label}+FolderAppearanceAction.values().map{it.label}
        for(lang in listOf("en","ru")){
            val ctx=base.createConfigurationContext(Configuration(base.resources.configuration).apply{setLocale(Locale.forLanguageTag(lang))})
            assertTrue(ids.map{ctx.getString(it)}.all{it.isNotBlank()})
        }
    }
}
