// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class FolderOpenStyleTest{
    private val p=Orientation.PORTRAIT
    private val l=Orientation.LANDSCAPE
    private fun workspace()=Workspace().apply{
        assertTrue(reconcile(listOf(CatalogItem("app:a","A",null),CatalogItem("app:b","B",null)),autoCategories=false))
        assertTrue(createFolder("folder:x","X",Workspace.ROOT))
        assertTrue(place("app:a","folder:x",8,p))
        assertTrue(place("app:b","folder:x",3,p))
    }
    @Test fun defaultsAndOpacity(){
        val style=FolderOpenStyle.DEFAULT
        assertTrue(style.valid());assertTrue(style.outline)
        assertEquals(41,style.fillArgb() ushr 24)
        assertEquals(0,style.copy(opacity=0).fillArgb() ushr 24)
        assertEquals(255,style.copy(opacity=100).fillArgb() ushr 24)
        assertFalse(style.copy(opacity=101).valid())
        assertFalse(style.copy(color=0).valid())
    }
    @Test fun strictRgbInput(){
        assertEquals(0xff12ab34.toInt(),FolderOpenStyle.parseColor("#12Ab34"))
        assertNull(FolderOpenStyle.parseColor("#123"))
        assertNull(FolderOpenStyle.parseColor("GGGGGG"))
        assertNull(FolderOpenStyle.parseColor("#ff123456"))
    }
    @Test fun positionDefaultsAndCrampedFallback(){
        assertEquals(FolderOpenPosition.BOTTOM,FolderOpenPosition.fromStored(null))
        assertEquals(FolderOpenPosition.BOTTOM,FolderOpenPosition.fromStored("invalid"))
        for(position in FolderOpenPosition.entries){
            assertEquals(4,position.before+position.body+position.after)
            assertEquals(position,position.fitting(400,100))
            assertEquals(FolderOpenPosition.FULL,position.fitting(100,100))
        }
    }
    @Test fun styleIsPerFolderAndResettable(){
        val w=workspace()
        val custom=FolderOpenStyle(0xff112233.toInt(),55,false)
        val before=w.get("folder:x")!!
        assertTrue(w.setFolderOpenStyle("folder:x",custom))
        assertEquals(before.copy(openStyle=custom),w.get("folder:x"))
        assertNull(w.get(Workspace.NEW)?.openStyle)
        assertTrue(w.setFolderOpenStyle("folder:x",null))
        assertEquals(before,w.get("folder:x"))
    }
    @Test fun styleRejectsInvalidTargetAndLockedMutation(){
        val w=workspace();val before=w.snapshot()
        assertFalse(w.setFolderOpenStyle("app:a",FolderOpenStyle.DEFAULT))
        assertFalse(w.setFolderOpenStyle("folder:x",FolderOpenStyle.DEFAULT.copy(opacity=-1)))
        w.locked=true
        assertFalse(w.setFolderOpenStyle("folder:x",FolderOpenStyle.DEFAULT))
        assertFalse(w.compactFolder("folder:x",p))
        assertEquals(before,w.snapshot())
    }
    @Test fun compactionPreservesOrderIdentityOtherOrientationAndOtherFolders(){
        val w=workspace();val before=w.snapshot().associateBy{it.id}
        assertTrue(w.compactFolder("folder:x",p))
        assertEquals(listOf("app:b","app:a"),w.children("folder:x",p).map{it.id})
        assertEquals(listOf(0,1),w.children("folder:x",p).map{it.portrait})
        for(entry in w.snapshot()){
            val old=before.getValue(entry.id)
            assertEquals(old.landscape,entry.landscape)
            assertEquals(old,entry.copy(portrait=old.portrait))
            if(entry.parent!="folder:x")assertEquals(old.portrait,entry.portrait)
        }
        assertTrue(w.compactFolder("folder:x",p))
        assertFalse(w.compactFolder(Workspace.ROOT,l))
    }
    @Test fun compactionReservesInvisibleProfileSlotsAndRetainsProfileIdentity(){
        val w=workspace()
        val hidden=Entry("profile:12345678-1234-1234-1234-123456789abc:10:com.example",Kind.APP,
            "Work","folder:x",0,6)
        assertTrue(w.restore(w.snapshot()+hidden,true))
        assertFalse(w.visible(hidden))
        assertTrue(w.compactFolder("folder:x",p))
        assertEquals(hidden,w.get(hidden.id))
        assertEquals(listOf(1,2),w.children("folder:x",p).map{it.portrait})
        w.visibleProfileApps=setOf(hidden.id)
        assertEquals(listOf(hidden.id,"app:b","app:a"),w.children("folder:x",p).map{it.id})
    }
    @Test fun emptyAndAlreadyCompactFoldersAreIdempotent(){
        val w=workspace()
        assertTrue(w.createFolder("folder:empty","Empty",Workspace.ROOT))
        val before=w.snapshot()
        assertTrue(w.compactFolder("folder:empty",p))
        assertSame(before,w.snapshot())
        assertTrue(w.compactFolder("folder:x",p))
        val packed=w.snapshot()
        assertTrue(w.compactFolder("folder:x",p))
        assertSame(packed,w.snapshot())
    }
    @Test fun landscapeCompactionDoesNotMovePortraitSlots(){
        val w=workspace()
        assertTrue(w.place("app:b","folder:x",9,l))
        val before=w.snapshot().associateBy{it.id}
        assertTrue(w.compactFolder("folder:x",l))
        assertEquals(listOf(0,1),w.children("folder:x",l).map{it.landscape})
        assertTrue(w.snapshot().all{it.portrait==before.getValue(it.id).portrait})
    }
    @Test fun invalidStyleOnNonFolderCannotBeRestored(){
        val w=workspace();val before=w.snapshot()
        assertFalse(w.restore(before.map{if(it.id=="app:a")it.copy(openStyle=FolderOpenStyle.DEFAULT)else it},true))
        assertEquals(before,w.snapshot())
    }
}
