package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test
class FolderSymbolsTest {
    @Test fun stableAndLegacyKeys(){
        assertEquals("games",FolderSymbols.forFolder("category:Игры"))
        assertEquals("games",FolderSymbols.forFolder("category:game_racing"))
        assertEquals("new",FolderSymbols.forFolder(Workspace.NEW))
        assertEquals("archive",FolderSymbols.forFolder(Workspace.ARCHIVE))
        assertEquals("generic",FolderSymbols.forFolder("folder:123"))
        assertEquals("finance",FolderSymbols.forFolder("category:Игры","finance"))
    }
    @Test fun userChoiceSurvivesRenameAndRejectsBadKeys(){
        val w=Workspace()
        assertTrue(w.createFolder("folder:x","X",Workspace.ROOT))
        assertTrue(w.setFolderSymbol("folder:x","medical"))
        assertTrue(w.rename("folder:x","Renamed"))
        assertEquals("medical",w.get("folder:x")?.folderSymbol)
        assertFalse(w.setFolderSymbol("folder:x","not-a-category"))
        assertTrue(w.setFolderSymbol("folder:x",null))
        assertNull(w.get("folder:x")?.folderSymbol)
    }
}
