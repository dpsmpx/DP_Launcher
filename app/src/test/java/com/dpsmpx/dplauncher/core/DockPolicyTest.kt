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
    @Test fun dockDirectAndRankedResultsMatchReferenceAcrossLargeCatalog(){
        val w=Workspace()
        assertTrue(w.reconcile((0 until 500).map{CatalogItem("app:pkg.$it","App $it",null)}))
        val stats=(0 until 500).associate{"app:pkg.$it" to LaunchStat((it%17).toLong(),it.toLong())}
        val ids=listOf("missing",Workspace.NEW,"app:pkg.5","app:pkg.5","app:pkg.12","app:pkg.9")+(0 until 500).map{"app:pkg.$it"}
        assertTrue(w.moveInto("app:pkg.12",Workspace.ARCHIVE))
        val available=w.snapshot().filter{w.visible(it)&&it.kind!=Kind.FOLDER&&!w.isArchived(it.id)}
        for(capacity in listOf(-1,0,1,6,12,100))for(mode in DockMode.entries){
            val limit=capacity.coerceIn(0,12)
            val expected=when(mode){
                DockMode.MANUAL->ids.distinct().mapNotNull{key->available.firstOrNull{it.id==key}}.take(limit)
                DockMode.RECENT,DockMode.FREQUENT->UsageRanking.rank(available,stats,mode==DockMode.FREQUENT,limit)
            }
            assertEquals(expected,DockPolicy.entries(w,mode,ids,stats,capacity))
        }
    }
    @Test fun badgesReuseBoundedLabels(){
        for(count in 1..99){
            val label=DockPolicy.badge(count,BadgeMode.COUNT)
            assertEquals(count.toString(),label)
            assertSame(label,DockPolicy.badge(count,BadgeMode.COUNT))
        }
        assertEquals("99+",DockPolicy.badge(Int.MAX_VALUE,BadgeMode.COUNT))
        assertNull(DockPolicy.badge(Int.MIN_VALUE,BadgeMode.COUNT))
    }
    @Test fun badges(){
        assertNull(DockPolicy.badge(10,BadgeMode.OFF));assertNull(DockPolicy.badge(0,BadgeMode.COUNT))
        assertEquals("",DockPolicy.badge(5,BadgeMode.DOT));assertEquals("5",DockPolicy.badge(5,BadgeMode.COUNT));assertEquals("99+",DockPolicy.badge(100,BadgeMode.COUNT))
    }
}
