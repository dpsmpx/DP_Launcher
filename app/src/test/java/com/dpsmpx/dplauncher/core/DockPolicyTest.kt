// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test
class DockPolicyTest{
    @Test fun noDuplicatesOrArchived(){
        val w=Workspace();w.reconcile(listOf(CatalogItem("app:a","A",null),CatalogItem("app:b","B",null)))
        w.moveInto("app:b",Workspace.ARCHIVE)
        val before=w.snapshot()
        assertEquals(listOf("app:a"),DockPolicy.entries(w,DockMode.MANUAL,listOf("app:a","app:a","app:b","missing"),emptyMap(),4).map{it.id})
        assertEquals(before,w.snapshot())
    }
    @Test fun rankingsAndCapacity(){
        val w=Workspace();w.reconcile(listOf(CatalogItem("app:a","A",null),CatalogItem("app:b","B",null)))
        val stats=mapOf("app:a" to LaunchStat(10,100),"app:b" to LaunchStat(2,200))
        assertEquals(listOf("app:b"),DockPolicy.entries(w,DockMode.RECENT,emptyList(),stats,1).map{it.id})
        assertEquals(listOf("app:a"),DockPolicy.entries(w,DockMode.FREQUENT,emptyList(),stats,1).map{it.id})
        assertTrue(DockPolicy.entries(w,DockMode.RECENT,emptyList(),stats,0).isEmpty())
    }
    @Test fun badges(){
        assertNull(DockPolicy.badge(10,BadgeMode.OFF));assertNull(DockPolicy.badge(0,BadgeMode.COUNT))
        assertEquals("",DockPolicy.badge(5,BadgeMode.DOT));assertEquals("5",DockPolicy.badge(5,BadgeMode.COUNT));assertEquals("99+",DockPolicy.badge(100,BadgeMode.COUNT))
    }
}
