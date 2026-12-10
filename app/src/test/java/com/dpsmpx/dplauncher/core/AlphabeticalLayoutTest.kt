// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test
class AlphabeticalLayoutTest{
    private val p=Orientation.PORTRAIT
    private val l=Orientation.LANDSCAPE
    private val ru=Locale.forLanguageTag("ru-RU")
    private fun fixture():Workspace=Workspace().apply{
        assertTrue(reconcile(listOf(CatalogItem("app:z","Яндекс",null),CatalogItem("app:a","альфа",null),CatalogItem("app:b","Бета",null),CatalogItem("app:c","Camera",null))))
        assertTrue(createFolder("outer","Outer",Workspace.ROOT))
        assertTrue(createFolder("inner","Separate",Workspace.ROOT))
        assertTrue(moveInto("app:z","outer"));assertTrue(moveInto("app:a","outer"));assertTrue(moveInto("app:b","outer"))
        assertTrue(createWeb("Link","https://example.com","outer"))
        assertTrue(moveInto("app:c",Workspace.ROOT))
    }
    @Test fun extractDirectAppsInAlphabeticalOrder(){
        val w=fixture();val before=w.snapshot()
        assertTrue(w.styleFolder("outer",123,"app:z"))
        assertTrue(w.extractAppsToDesktop("outer",p,locale=ru))
        for(o in listOf(p,l))assertEquals(listOf("app:c","app:a","app:b","app:z"),w.children(Workspace.ROOT,o).filter{it.kind==Kind.APP}.map{it.id})
        assertEquals(before.map{it.id}.toSet(),w.snapshot().map{it.id}.toSet())
        assertEquals(Workspace.ROOT,w.get("inner")?.parent)
        assertEquals("outer",w.snapshot().single{it.kind==Kind.WEB}.parent)
        assertNull(w.get("outer")?.folderIcon)
    }
    @Test fun capacityFailureIsAtomic(){
        val w=fixture();val before=w.snapshot()
        assertFalse(w.extractAppsToDesktop("outer",p,4,ru))
        assertEquals(before,w.snapshot())
        assertFalse(w.extractAppsToDesktop("outer",l,4,ru))
        assertEquals(before,w.snapshot())
    }
    @Test fun sortCompactsOnlyCurrentOrientationAndRespectsFolders(){
        val w=fixture()
        assertTrue(w.extractAppsToDesktop("outer",p,locale=ru))
        assertTrue(w.createFolder("fixed","Fixed",Workspace.ROOT))
        assertTrue(w.createWeb("Desktop link","https://example.org",Workspace.ROOT))
        assertTrue(w.place("app:a",Workspace.ROOT,15,p))
        val before=w.snapshot()
        assertTrue(w.sortDesktopApps(p,locale=ru))
        val collator=java.text.Collator.getInstance(ru).apply{strength=java.text.Collator.PRIMARY}
        val apps=w.children(Workspace.ROOT,p).filter{it.kind==Kind.APP}
        assertEquals(apps.map{it.label}.sortedWith(collator),apps.map{it.label})
        for(e in before){
            assertEquals(e.landscape,w.get(e.id)?.landscape)
            if(e.kind!=Kind.APP||e.parent!=Workspace.ROOT)assertEquals(e,w.get(e.id))
        }
        assertTrue(apps.all{it.portrait<15})
    }
    @Test fun lockedArchiveAndUnavailableProfilesRemainUntouched(){
        val w=fixture()
        val work=CatalogItem(ProfileIdentity.scope("12345678-1234-1234-1234-123456789abc",5)+"com.work","А",null)
        assertTrue(w.reconcile(w.snapshot().filter{it.kind==Kind.APP}.map{CatalogItem(it.id,it.label,null)}+work))
        assertTrue(w.moveInto(work.id,"outer"))
        assertTrue(w.moveInto("app:b",Workspace.ARCHIVE))
        val before=w.snapshot();w.locked=true
        assertFalse(w.extractAppsToDesktop("outer",p));assertFalse(w.sortDesktopApps(p))
        assertEquals(before,w.snapshot());w.locked=false
        assertFalse(w.extractAppsToDesktop(Workspace.ARCHIVE,p))
        assertTrue(w.extractAppsToDesktop("outer",p))
        assertEquals("outer",w.get(work.id)?.parent);assertEquals(Workspace.ARCHIVE,w.get("app:b")?.parent)
    }
    @Test fun deterministicCaseInsensitiveTieAndHiddenRootReservation(){
        val w=Workspace()
        val work=CatalogItem(ProfileIdentity.scope("12345678-1234-1234-1234-123456789abc",5)+"com.work","Hidden",null)
        assertTrue(w.reconcile(listOf(CatalogItem("app:b","alpha",null),CatalogItem("app:a","Alpha",null),work)))
        for(id in listOf(work.id,"app:b","app:a"))assertTrue(w.moveInto(id,Workspace.ROOT))
        val hidden=w.get(work.id)
        assertTrue(w.sortDesktopApps(p,locale=Locale.ENGLISH))
        assertEquals(hidden,w.get(work.id))
        assertEquals(listOf("app:a","app:b"),w.children(Workspace.ROOT,p).filter{it.kind==Kind.APP}.map{it.id})
    }
}
