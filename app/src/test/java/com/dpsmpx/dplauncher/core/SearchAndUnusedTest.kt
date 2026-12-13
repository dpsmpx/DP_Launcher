// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test
class SearchAndUnusedTest {
    private val a=Entry("a",Kind.APP,"Терминал",Workspace.ROOT,0,0)
    private val b=Entry("b",Kind.APP,"Termux",Workspace.ROOT,1,1)
    @Test fun exactAliasAndTranslit(){
        assertEquals(listOf(a),SearchMatcher.search("terminal",listOf(a,b)))
        assertEquals(listOf(b),SearchMatcher.search("консоль",listOf(a,b),mapOf("b" to listOf("Консоль"))))
        assertEquals(listOf(b),SearchMatcher.search("еукьгч",listOf(a,b)))
        assertTrue(SearchMatcher.search("terminal",listOf(a,b),extended=false).isEmpty())
    }
    @Test fun normalized(){val e=a.copy(label="Ёлка");assertEquals(listOf(e),SearchMatcher.search("елка",listOf(e)))}
    @Test fun hiddenAliases(){val w=Workspace();assertTrue(w.reconcile(listOf(CatalogItem("a","A",null))));assertTrue(w.moveInto("a",Workspace.ARCHIVE));assertTrue(w.search("test",mapOf("a" to listOf("test"))).isEmpty())}
    @Test fun staleSelectionCannotPartiallyArchive(){
        val shown=listOf(a,b)
        assertEquals(listOf("a","b"),UnusedPolicy.confirmed(shown,booleanArrayOf(true,true),shown))
        assertEquals(listOf("a"),UnusedPolicy.confirmed(shown,booleanArrayOf(true,false),listOf(a)))
        assertNull(UnusedPolicy.confirmed(shown,booleanArrayOf(true,true),listOf(a)))
        assertNull(UnusedPolicy.confirmed(shown,booleanArrayOf(true,false),listOf(a.copy(parent=Workspace.ARCHIVE))))
        assertNull(UnusedPolicy.confirmed(shown,booleanArrayOf(false,false),shown))
        assertNull(UnusedPolicy.confirmed(shown,booleanArrayOf(true),shown))
        assertNull(UnusedPolicy.confirmed(listOf(a,a),booleanArrayOf(true,true),shown))
    }
    @Test fun invalidOrFutureUsageNeverSuggestsArchiving(){
        val d=UnusedPolicy.DAY_MS;val now=100*d
        for(stat in listOf(LaunchStat(0,10*d),LaunchStat(-1,10*d),LaunchStat(1,0),LaunchStat(1,now+1))){
            assertTrue(UnusedPolicy.candidates(listOf(a),mapOf("a" to d),mapOf("a" to stat),now,30).isEmpty())
        }
        assertTrue(UnusedPolicy.candidates(listOf(a),mapOf("a" to now+1),emptyMap(),now,30).isEmpty())
        assertTrue(UnusedPolicy.candidates(listOf(a),mapOf("a" to d),emptyMap(),0,30).isEmpty())
        assertEquals(listOf(a),UnusedPolicy.candidates(listOf(a),mapOf("a" to 70*d),mapOf("a" to LaunchStat(1,70*d)),now,30))
    }
    @Test fun recommendationsNeedObservation(){
        val d=UnusedPolicy.DAY_MS;val now=100*d
        assertEquals(listOf(a),UnusedPolicy.candidates(listOf(a,b),mapOf("a" to 10*d,"b" to 10*d),mapOf("b" to LaunchStat(1,95*d)),now,30))
        assertTrue(UnusedPolicy.candidates(listOf(a),emptyMap(),emptyMap(),now,30).isEmpty())
    }
}
