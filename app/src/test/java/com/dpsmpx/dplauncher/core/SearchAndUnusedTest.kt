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
    @Test fun recommendationsNeedObservation(){
        val d=UnusedPolicy.DAY_MS;val now=100*d
        assertEquals(listOf(a),UnusedPolicy.candidates(listOf(a,b),mapOf("a" to 10*d,"b" to 10*d),mapOf("b" to LaunchStat(1,95*d)),now,30))
        assertTrue(UnusedPolicy.candidates(listOf(a),emptyMap(),emptyMap(),now,30).isEmpty())
    }
}
