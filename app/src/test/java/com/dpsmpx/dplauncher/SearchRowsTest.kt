// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import com.dpsmpx.dplauncher.core.Entry
import com.dpsmpx.dplauncher.core.Kind
import com.dpsmpx.dplauncher.core.Workspace
import com.dpsmpx.dplauncher.core.PhoneHit
import org.junit.Assert.*
import org.junit.Test

class SearchRowsTest{
    private fun entries(n:Int)=List(n){Entry("app:$it",Kind.APP,"App $it",Workspace.ROOT,it,it)}
    @Test fun contactProjectionDistinguishesFailureEmptyAndPartialWithoutLosingHits(){
        val hit=PhoneHit("Demo","1234")
        val complete=com.dpsmpx.dplauncher.core.ContactScanResult(listOf(hit))
        assertEquals(listOf(SearchRow.Contact(hit)),SearchRows.contacts(complete,true))
        assertEquals(listOf(SearchRow.Contact(hit),SearchRow.ContactLimited),
            SearchRows.contacts(complete.copy(truncated=true),false))
        val empty=com.dpsmpx.dplauncher.core.ContactScanResult(emptyList())
        assertEquals(emptyList<SearchRow>(),SearchRows.contacts(empty,false))
        assertEquals(listOf(SearchRow.ContactEmpty),SearchRows.contacts(empty,true))
        for(explicit in listOf(false,true)){
            assertEquals(listOf(SearchRow.ContactLimited),SearchRows.contacts(empty.copy(truncated=true),explicit))
            assertEquals(listOf(SearchRow.ContactUnavailable,SearchRow.ContactRetry),SearchRows.contacts(null,explicit))
        }
    }
    @Test fun contactExpansionAndScanTruncationAreIndependent(){
        val hit=PhoneHit("Demo","1234")
        val response=com.dpsmpx.dplauncher.core.ContactScanResult(listOf(hit),truncated=true,moreMatches=true)
        assertEquals(listOf(SearchRow.Contact(hit),SearchRow.ContactLimited,SearchRow.ContactMore(60)),
            SearchRows.contacts(response,true))
        assertEquals(listOf(SearchRow.Contact(hit),SearchRow.ContactLimited,SearchRow.ContactDisplayLimit),
            SearchRows.contacts(response,true,100))
        assertEquals(listOf(SearchRow.Contact(hit),SearchRow.ContactMore(90)),
            SearchRows.contacts(response.copy(truncated=false),false,60))
        assertEquals(listOf(SearchRow.Contact(hit)),SearchRows.contacts(response.copy(truncated=false,moreMatches=false),true))
    }
    @Test fun lazyLocalListDoesNotReadUnrequestedEntries(){
        val source=entries(2000)
        var reads=0
        val counting=object:AbstractList<Entry>(){
            override val size=source.size
            override fun get(index:Int):Entry{reads++;return source[index]}
        }
        val rows=SearchRows.local(counting)
        assertEquals(2000,rows.size)
        assertEquals(0,reads)
        assertEquals(SearchRow.App(source.last()),rows.last())
        assertEquals(1,reads)
        assertEquals(SearchRow.App(source.first()),SearchRows.firstLocal(rows))
        assertEquals(2,reads)
        assertTrue(runCatching{rows[-1]}.isFailure)
        assertTrue(runCatching{rows[2000]}.isFailure)
    }
    @Test fun projectionEqualityHashAndAnchorsMatchMaterializedList(){
        val input=entries(2000)
        val rows=SearchRows.local(input)
        val materialized=input.map{SearchRow.App(it)}
        assertEquals(materialized,rows)
        assertEquals(rows,materialized)
        assertEquals(materialized.hashCode(),rows.hashCode())
        assertEquals(rows,SearchRows.local(input.toList()))
        assertNotEquals(rows,SearchRows.local(input.reversed()))
        assertEquals(1999,rows.indexOf(materialized.last()))
        assertEquals(-1,rows.indexOf(SearchRow.ContactLoading))
        val repeated=SearchRows.local(listOf(input[0],input[1],input[0]))
        assertEquals(0,repeated.indexOf(materialized.first()))
        assertEquals(2,repeated.lastIndexOf(materialized.first()))
    }
    @Test fun joinedSourcesKeepOrderAndCrossBoundaryListSemantics(){
        val local=SearchRows.local(entries(50))
        val contact=SearchRow.Contact(PhoneHit("Demo","1234"))
        val web=SearchRow.Web("https://example.test",true)
        val joined=SearchRows.join(listOf(listOf(web),emptyList(),local,listOf(contact)))
        val expected=listOf(web)+local+contact
        assertEquals(expected,joined)
        assertEquals(joined,expected)
        assertEquals(expected.hashCode(),joined.hashCode())
        assertEquals(51,joined.indexOf(contact))
        assertEquals(50,joined.indexOf(local.last()))
        assertEquals(0,joined.lastIndexOf(web))
        assertEquals(joined,SearchRows.join(listOf(expected.take(3),expected.drop(3))))
        assertNotEquals(joined,SearchRows.join(listOf(local,listOf(web,contact))))
        assertSame(local,SearchRows.join(listOf(emptyList(),local)))
        assertTrue(SearchRows.join(listOf(emptyList())).isEmpty())
        assertNull(SearchRows.firstLocal(emptyList()))
        assertNull(SearchRows.firstLocal(listOf(SearchRow.History("abc"))))
        assertEquals(local.first(),SearchRows.firstLocal(joined))
        assertTrue(runCatching{joined[joined.size]}.isFailure)
    }
}
