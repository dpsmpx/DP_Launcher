// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test
class FolderAccessTest{
    @Test fun allMasksAndInheritance(){
        val defaults=FolderAccess(false,true,false)
        assertEquals(defaults,FolderAccess.resolve(null,defaults))
        for(i in 0..7)assertEquals(i,FolderAccess.resolve(i,defaults).mask())
        assertFalse(FolderAccess.resolve(0,defaults).continuous)
    }
    @Test fun perFolderIndependentAndLocked(){
        val w=Workspace();assertTrue(w.createFolder("one","One",Workspace.ROOT));assertTrue(w.createFolder("two","Two",Workspace.ROOT))
        assertTrue(w.setFolderModes("one",7));assertNull(w.get("two")?.folderModes)
        assertFalse(w.setFolderModes("one",8))
        w.locked=true;assertFalse(w.setFolderModes("one",null));assertEquals(7,w.get("one")?.folderModes)
        w.locked=false;assertTrue(w.setFolderModes("one",null));assertNull(w.get("one")?.folderModes)
    }
}
