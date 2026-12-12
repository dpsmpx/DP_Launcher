// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class EmbeddedSearchTest{
    @Test fun endpointRequiresHttpsAndPreservesServerPrefix(){
        assertEquals("https://search.example.org/search",EmbeddedSearchPolicy.endpoint("https://search.example.org/"))
        assertEquals("https://search.example.org/instance/search",EmbeddedSearchPolicy.endpoint("https://search.example.org/instance/"))
        assertEquals("https://search.example.org/search",EmbeddedSearchPolicy.endpoint("https://search.example.org/search"))
        for(bad in listOf("http://example.org","https://u:p@example.org","https://example.org/?q=x","https://example.org/#x","https://example.org/a/../b","https://example.org/%2e%2e","javascript:alert(1)","https://example.org:99999"))assertNull(bad,EmbeddedSearchPolicy.endpoint(bad))
    }
    @Test fun queryEncodingIsBoundedAndDirectUrlsAreNotSent(){
        assertNull(EmbeddedSearchPolicy.query("https://example.org"))
        assertNull(EmbeddedSearchPolicy.query("a"))
        assertNull(EmbeddedSearchPolicy.query("x".repeat(513)))
        assertNull(EmbeddedSearchPolicy.query("x\ny"))
        val body=EmbeddedSearchPolicy.body("привет & Kotlin","ru")
        assertTrue(body.contains("q=%D0%BF"))
        assertTrue(body.contains("%26+Kotlin"))
        assertTrue(body.endsWith("language=ru&safesearch=1"))
    }
    @Test fun resultLinksRejectCredentialsAndActiveSchemes(){
        for(bad in listOf("javascript:alert(1)","file:///tmp/x","intent://host","https://u:p@example.org","https://example.org\n","//example.org"))assertNull(bad,EmbeddedSearchPolicy.resultUrl(bad))
        assertEquals("https://example.org/a?q=x",EmbeddedSearchPolicy.resultUrl("https://example.org/a?q=x"))
        assertEquals("http://example.org/",EmbeddedSearchPolicy.resultUrl("http://example.org/"))
    }
    @Test fun displayIsPlainBoundedText(){
        assertEquals("a b",EmbeddedSearchPolicy.display("a\u202eb",20))
        assertEquals("abc",EmbeddedSearchPolicy.display("abcdef",3))
    }
    @Test fun obsoleteCompletionCannotReplaceNewRequestEvenWithSameQuery(){
        val session=EmbeddedSearchSession()
        val old=session.begin("https://a.org/search","query","en")
        session.clear()
        val next=session.begin(old.endpoint,old.query,old.language)
        val hit=EmbeddedWebHit("Title","https://example.org","Snippet")
        assertFalse(session.complete(old,listOf(hit)))
        assertEquals(EmbeddedSearchSession.State.LOADING,session.state)
        assertTrue(session.complete(next,listOf(hit)))
        assertEquals(listOf(hit),session.hits)
        assertFalse(session.complete(next,emptyList()))
    }
    @Test fun diagnosticErrorsAreDistinctAndClearable(){
        val session=EmbeddedSearchSession()
        for(state in EmbeddedSearchSession.State.entries.filter{it.isFailure}){
            val token=session.begin("https://a.org/search",EmbeddedSearchPolicy.PROBE_QUERY,"en")
            assertTrue(session.complete(token,emptyList(),state))
            assertEquals(state,session.state)
            session.clear()
            assertFalse(session.complete(token,emptyList(),state))
        }
        assertFalse(EmbeddedSearchSession.State.EMPTY.isFailure)
        assertFalse(EmbeddedSearchSession.State.LOADING.isFailure)
    }
    @Test fun partialResponsePreservesHitsAndDistinguishesEmpty(){
        val session=EmbeddedSearchSession()
        val hit=EmbeddedWebHit("Title","https://example.org","Snippet")
        val token=session.begin("https://a.org/search","query","en")
        assertTrue(session.complete(token,EmbeddedSearchResponse((1..20).flatMap{listOf(pageHit(it),pageHit(it))},true)))
        assertEquals(EmbeddedSearchSession.State.PARTIAL_RESULTS,session.state)
        assertEquals(EmbeddedSearchPolicy.LIMIT,session.hits.size)
        assertEquals((1..10).map(::pageHit),session.hits)
        assertFalse(session.state.isFailure)
        val next=session.begin(token.endpoint,token.query,token.language)
        assertFalse(session.complete(token,EmbeddedSearchResponse(listOf(hit),true)))
        assertTrue(session.complete(next,EmbeddedSearchResponse(emptyList(),true)))
        assertEquals(EmbeddedSearchSession.State.PARTIAL_EMPTY,session.state)
        assertFalse(session.state.isFailure)
        assertTrue(session.hits.isEmpty())
        session.clear()
        assertEquals(EmbeddedSearchSession.State.IDLE,session.state)
    }
    @Test fun transportFailureTakesPriorityAndCannotRetainHits(){
        val session=EmbeddedSearchSession()
        val token=session.begin("https://a.org/search","query","en")
        assertTrue(session.complete(token,EmbeddedSearchResponse(listOf(EmbeddedWebHit("Title","https://example.org","")),true),
            EmbeddedSearchSession.State.TIMEOUT))
        assertEquals(EmbeddedSearchSession.State.TIMEOUT,session.state)
        assertTrue(session.hits.isEmpty())
        val next=session.begin(token.endpoint,token.query,token.language)
        assertTrue(session.complete(next,EmbeddedSearchResponse(emptyList())))
        assertEquals(EmbeddedSearchSession.State.EMPTY,session.state)
    }
    @Test fun refinementsRejectCommandsLinksControlsAndOversize(){
        for(bad in listOf("apps/ banking","CONTACTS/ name","web/ query","https://example.org",
            "example.org","a://b","x\ny","a\u202eb","a\u2028b","x".repeat(161),"a")){
            assertNull(bad,EmbeddedSearchPolicy.refinement(bad))
        }
        assertEquals("русский запрос",EmbeddedSearchPolicy.refinement(" русский запрос "))
    }
    @Test fun refinementsAreBoundedDeduplicatedAndPreservePriority(){
        val items=listOf(EmbeddedRefinement("original",true),EmbeddedRefinement("Fixed",true),
            EmbeddedRefinement(" fixed ",false),EmbeddedRefinement("apps/ bank",false))+
            (1..20).map{EmbeddedRefinement("suggestion $it",false)}
        val accepted=EmbeddedSearchPolicy.refinements("ORIGINAL",items)
        assertEquals(6,accepted.size)
        assertEquals(EmbeddedRefinement("Fixed",true),accepted.first())
        assertEquals("suggestion 5",accepted.last().query)
    }
    @Test fun laterCorrectionsPromoteEarlierSuggestionsAndDisplaceLowerPriority(){
        val s=EmbeddedSearchSession()
        val first=s.begin("https://a.org/search","query","en")
        val suggestions=(1..6).map{EmbeddedRefinement("suggestion $it",false)}
        assertTrue(s.complete(first,EmbeddedSearchResponse(listOf(pageHit(1)),refinements=suggestions)))
        val next=requireNotNull(s.beginMore(first.endpoint,first.query,first.language))
        val corrections=listOf(EmbeddedRefinement("Suggestion 4",true),EmbeddedRefinement("new correction",true),
            EmbeddedRefinement("QUERY",true),EmbeddedRefinement("apps/ banking",true))
        assertTrue(s.complete(next,EmbeddedSearchResponse(listOf(pageHit(2)),refinements=corrections)))
        assertEquals(listOf(corrections[0],corrections[1],suggestions[0],suggestions[1],suggestions[2],suggestions[4]),s.refinements)
        assertEquals(6,s.refinements.size)
        val third=requireNotNull(s.beginMore(first.endpoint,first.query,first.language))
        assertTrue(s.complete(third,EmbeddedSearchResponse(listOf(pageHit(3)),
            refinements=listOf(EmbeddedRefinement("suggestion 4",false),EmbeddedRefinement("new correction",false)))))
        assertEquals(corrections.take(2),s.refinements.take(2))
    }
    @Test fun nextPageTracksOnlyCommittedPagesAndNeverExceedsLimit(){
        val s=EmbeddedSearchSession()
        assertNull(s.nextPage)
        val first=s.begin("https://a.org/search","query","en")
        assertNull(s.nextPage)
        assertTrue(s.complete(first,listOf(pageHit(1))))
        assertEquals(2,s.nextPage)
        for(page in 2..5){
            val token=requireNotNull(s.beginMore(first.endpoint,first.query,first.language))
            assertEquals(page,token.page)
            assertNull(s.nextPage)
            assertTrue(s.complete(token,emptyList(),EmbeddedSearchSession.State.LIMITED))
            assertEquals(page,s.nextPage)
            val retry=requireNotNull(s.beginMore(first.endpoint,first.query,first.language))
            assertTrue(s.cancelMore())
            assertEquals(page,s.nextPage)
            assertFalse(s.complete(retry,listOf(pageHit(99))))
            assertTrue(s.complete(requireNotNull(s.beginMore(first.endpoint,first.query,first.language)),listOf(pageHit(page))))
        }
        assertNull(s.nextPage)
        assertTrue(s.reachedPageEnd)
        s.clear();assertNull(s.nextPage)
    }
    @Test fun refinementsAreScopedToOneSuccessfulRequestEvenWithoutHits(){
        val session=EmbeddedSearchSession()
        val token=session.begin("https://a.org/search","query","en")
        val response=EmbeddedSearchResponse(emptyList(),true,listOf(EmbeddedRefinement("better query",true)))
        assertTrue(session.complete(token,response))
        assertEquals(EmbeddedSearchSession.State.PARTIAL_EMPTY,session.state)
        assertEquals(response.refinements,session.refinements)
        val next=session.begin(token.endpoint,"new query",token.language)
        assertTrue(session.refinements.isEmpty())
        assertFalse(session.complete(token,response))
        assertTrue(session.complete(next,response,EmbeddedSearchSession.State.TIMEOUT))
        assertTrue(session.refinements.isEmpty())
        session.clear()
        assertTrue(session.refinements.isEmpty())
    }
    @Test fun categoriesUseFixedWireIdentifiersAndDefaultGeneral(){
        assertEquals(EmbeddedCategory.GENERAL,EmbeddedCategory.fromStored("invalid"))
        assertNull(EmbeddedCategory.fromWire("unknown"))
        for(category in EmbeddedCategory.entries){
            assertEquals(category,EmbeddedCategory.fromStored(category.name))
            assertEquals(category,EmbeddedCategory.fromWire(category.wire))
            val body=EmbeddedSearchPolicy.body("query","en",2,EmbeddedSearchOptions(category=category))
            assertTrue(body.contains("&categories="+category.wire+"&language=en"))
        }
        assertTrue(EmbeddedSearchPolicy.body("query","en").contains("&categories=general&"))
    }
    @Test fun categoryChangeCannotReusePages(){
        val s=EmbeddedSearchSession()
        val options=EmbeddedSearchOptions(category=EmbeddedCategory.NEWS)
        val first=s.begin("https://a.org/search","query","en",options)
        assertTrue(s.complete(first,listOf(pageHit(1))))
        assertNull(s.beginMore(first.endpoint,first.query,"en",options.copy(category=EmbeddedCategory.SCIENCE)))
        val next=requireNotNull(s.beginMore(first.endpoint,first.query,"en",options))
        assertEquals(EmbeddedCategory.NEWS,next.options.category)
        val fresh=s.begin(first.endpoint,first.query,"en",options.copy(category=EmbeddedCategory.IMAGES))
        assertFalse(s.complete(next,listOf(pageHit(2))))
        assertTrue(s.hits.isEmpty());assertEquals(EmbeddedCategory.IMAGES,fresh.options.category)
    }
    @Test fun publishedDayAcceptsOnlyValidCalendarDates(){
        assertEquals("2024-02-29",EmbeddedSearchPolicy.publishedDay("2024-02-29T10:00:00Z"))
        assertEquals("2026-12-01",EmbeddedSearchPolicy.publishedDay("2026-12-01 09:00:00+0000"))
        for(raw in listOf(null,"yesterday","2026-02-29","1900-02-29","0000-01-01","2026-13-01",
            "2026-04-31","2026-01-00","2026-01-01<bad>","2026-1-01","x".repeat(65))){
            assertNull(EmbeddedSearchPolicy.publishedDay(raw))
        }
    }
    @Test fun filterOptionsUseStableWireValuesAndSafeDefaults(){
        assertEquals(EmbeddedPeriod.ANY,EmbeddedPeriod.fromStored("invalid"))
        assertEquals(EmbeddedSafeSearch.MODERATE,EmbeddedSafeSearch.fromStored(null))
        assertEquals(EmbeddedSafeSearch.MODERATE,EmbeddedSafeSearch.fromStored("3"))
        for(period in EmbeddedPeriod.entries)for(safe in EmbeddedSafeSearch.entries){
            assertEquals(period,EmbeddedPeriod.fromStored(period.name))
            assertEquals(safe,EmbeddedSafeSearch.fromStored(safe.name))
            val options=EmbeddedSearchOptions(period,safe)
            val body=EmbeddedSearchPolicy.body("query","en",3,options)
            assertTrue(body.contains("&safesearch="+safe.wire))
            if(period.wire==null)assertFalse(body.contains("time_range"))
            else assertTrue(body.contains("&time_range="+period.wire))
            assertTrue(body.endsWith("&pageno=3"))
        }
        assertEquals(EmbeddedSearchPolicy.body("query","en"),EmbeddedSearchPolicy.body("query","en",1,EmbeddedSearchOptions.DEFAULT))
    }
    @Test fun filterIdentityPreventsMixingPagesAndSurvivesCancel(){
        val s=EmbeddedSearchSession()
        val options=EmbeddedSearchOptions(EmbeddedPeriod.MONTH,EmbeddedSafeSearch.STRICT)
        val first=s.begin("https://a.org/search","query","en",options)
        assertTrue(s.complete(first,listOf(pageHit(1))))
        assertTrue(s.matches(first.endpoint,first.query,options))
        assertFalse(s.matches(first.endpoint,first.query))
        assertNull(s.beginMore(first.endpoint,first.query,first.language))
        val next=requireNotNull(s.beginMore(first.endpoint,first.query,first.language,options))
        assertEquals(options,next.options);assertEquals(2,next.page)
        assertTrue(s.cancelMore())
        assertEquals(options,s.request?.options)
        assertFalse(s.complete(next,listOf(pageHit(2))))
        val fresh=s.begin(first.endpoint,first.query,first.language,EmbeddedSearchOptions.DEFAULT)
        assertTrue(s.hits.isEmpty());assertFalse(s.complete(next,listOf(pageHit(2))))
        assertTrue(s.complete(fresh,listOf(pageHit(3))))
        assertEquals(listOf(pageHit(3)),s.hits)
    }
    @Test fun pageBodyIsBoundedAndFirstPageRemainsCompatible(){
        assertFalse(EmbeddedSearchPolicy.body("query","en").contains("pageno"))
        assertTrue(EmbeddedSearchPolicy.body("query","en",2).endsWith("&pageno=2"))
        for(page in listOf(0,6,Int.MAX_VALUE))assertTrue(runCatching{EmbeddedSearchPolicy.body("query","en",page)}.isFailure)
    }
    private fun pageHit(id:Int)=EmbeddedWebHit("Hit $id","https://example.org/$id","")
    @Test fun pagesAppendDistinctRowsAndKeepInitialOrder(){
        val s=EmbeddedSearchSession()
        val first=s.begin("https://a.org/search","query","en")
        assertTrue(s.complete(first,EmbeddedSearchResponse(listOf(pageHit(1),pageHit(2)),true,
            listOf(EmbeddedRefinement("first suggestion",false)))))
        assertTrue(s.canLoadMore)
        assertNull(s.beginMore(first.endpoint,"other query","en"))
        assertNull(s.beginMore(first.endpoint,first.query,"ru"))
        val next=requireNotNull(s.beginMore(first.endpoint,first.query,first.language))
        assertEquals(2,next.page);assertTrue(s.isLoadingMore);assertFalse(s.canLoadMore)
        assertEquals(listOf(pageHit(1),pageHit(2)),s.hits)
        assertNull(s.beginMore(first.endpoint,first.query,first.language))
        assertTrue(s.complete(next,EmbeddedSearchResponse(listOf(pageHit(2),pageHit(3),pageHit(3)),
            false,listOf(EmbeddedRefinement("second suggestion",true)))))
        assertEquals(listOf(pageHit(1),pageHit(2),pageHit(3)),s.hits)
        assertEquals(2,s.loadedPage)
        assertEquals(EmbeddedSearchSession.State.PARTIAL_RESULTS,s.state)
        assertEquals(2,s.refinements.size)
        assertTrue(s.canLoadMore)
    }
    @Test fun pageFailureAndCancellationPreserveResultsAndRetrySamePage(){
        val s=EmbeddedSearchSession()
        val first=s.begin("https://a.org/search","query","en")
        assertTrue(s.complete(first,listOf(pageHit(1))))
        val second=requireNotNull(s.beginMore(first.endpoint,first.query,first.language))
        assertTrue(s.complete(second,emptyList(),EmbeddedSearchSession.State.LIMITED))
        assertEquals(EmbeddedSearchSession.State.LIMITED,s.pageError)
        assertEquals(EmbeddedSearchSession.State.RESULTS,s.state)
        assertEquals(1,s.loadedPage);assertEquals(listOf(pageHit(1)),s.hits)
        val retry=requireNotNull(s.beginMore(first.endpoint,first.query,first.language))
        assertEquals(2,retry.page);assertNull(s.pageError)
        assertTrue(s.cancelMore())
        assertFalse(s.complete(retry,listOf(pageHit(9))))
        assertTrue(s.canLoadMore);assertEquals(listOf(pageHit(1)),s.hits)
        val last=requireNotNull(s.beginMore(first.endpoint,first.query,first.language))
        assertEquals(2,last.page)
        s.begin(first.endpoint,"new query","en")
        assertFalse(s.complete(last,listOf(pageHit(10))))
        assertTrue(s.hits.isEmpty());assertEquals(0,s.loadedPage)
    }
    @Test fun incompleteEmptyOrDuplicatePageCanRetryWithoutLosingCommittedRows(){
        for(duplicate in listOf(false,true)){
            val s=EmbeddedSearchSession()
            val options=EmbeddedSearchOptions(EmbeddedPeriod.DAY,EmbeddedSafeSearch.STRICT,EmbeddedCategory.NEWS)
            val first=s.begin("https://a.org/search","query","ru",options)
            val suggestion=EmbeddedRefinement("first suggestion",false)
            assertTrue(s.complete(first,EmbeddedSearchResponse(listOf(pageHit(1)),false,listOf(suggestion))))
            val page=requireNotNull(s.beginMore(first.endpoint,first.query,first.language,options))
            val failed=EmbeddedSearchResponse(if(duplicate)listOf(pageHit(1))else emptyList(),true,
                listOf(EmbeddedRefinement("failed page suggestion",false)))
            assertTrue(s.complete(page,failed))
            assertEquals(EmbeddedSearchSession.State.RESULTS,s.state)
            assertEquals(EmbeddedSearchSession.State.PARTIAL_EMPTY,s.pageError)
            assertEquals(1,s.loadedPage)
            assertEquals(listOf(pageHit(1)),s.hits)
            assertEquals(listOf(suggestion),s.refinements)
            assertTrue(s.canLoadMore);assertFalse(s.reachedPageEnd)
            val retry=requireNotNull(s.beginMore(first.endpoint,first.query,first.language,options))
            assertEquals(2,retry.page);assertEquals(options,retry.options)
            assertFalse(s.complete(page,listOf(pageHit(9))))
            assertNull(s.pageError)
            assertTrue(s.complete(retry,listOf(pageHit(2))))
            assertEquals(2,s.loadedPage)
            assertEquals(listOf(pageHit(1),pageHit(2)),s.hits)
            assertEquals(EmbeddedSearchSession.State.RESULTS,s.state)
        }
    }
    @Test fun partialLastPageDoesNotConsumePageBudgetUntilSuccessful(){
        val s=EmbeddedSearchSession()
        val first=s.begin("https://a.org/search","query","en")
        assertTrue(s.complete(first,listOf(pageHit(1))))
        for(page in 2..4){
            val token=requireNotNull(s.beginMore(first.endpoint,first.query,first.language))
            assertEquals(page,token.page)
            assertTrue(s.complete(token,listOf(pageHit(page))))
        }
        val failed=requireNotNull(s.beginMore(first.endpoint,first.query,first.language))
        assertEquals(5,failed.page)
        assertTrue(s.complete(failed,EmbeddedSearchResponse(emptyList(),true)))
        assertEquals(4,s.loadedPage);assertTrue(s.canLoadMore);assertFalse(s.reachedPageEnd)
        val cancelled=requireNotNull(s.beginMore(first.endpoint,first.query,first.language))
        assertTrue(s.cancelMore())
        assertFalse(s.complete(cancelled,listOf(pageHit(6))))
        val retry=requireNotNull(s.beginMore(first.endpoint,first.query,first.language))
        assertEquals(5,retry.page)
        assertTrue(s.complete(retry,EmbeddedSearchResponse(listOf(pageHit(5)),true)))
        assertEquals(5,s.loadedPage);assertEquals(5,s.hits.size)
        assertEquals(EmbeddedSearchSession.State.PARTIAL_RESULTS,s.state)
        assertFalse(s.canLoadMore);assertTrue(s.reachedPageEnd)
    }
    @Test fun successfulEmptyRetryEndsPaginationAndKeepsEarlierPartialWarning(){
        val s=EmbeddedSearchSession()
        val first=s.begin("https://a.org/search","query","en")
        assertTrue(s.complete(first,EmbeddedSearchResponse(listOf(pageHit(1)),true)))
        val page=requireNotNull(s.beginMore(first.endpoint,first.query,first.language))
        assertTrue(s.complete(page,EmbeddedSearchResponse(emptyList(),true)))
        assertEquals(EmbeddedSearchSession.State.PARTIAL_RESULTS,s.state)
        assertEquals(EmbeddedSearchSession.State.PARTIAL_EMPTY,s.pageError)
        val retry=requireNotNull(s.beginMore(first.endpoint,first.query,first.language))
        assertTrue(s.complete(retry,emptyList()))
        assertEquals(2,s.loadedPage);assertFalse(s.canLoadMore);assertTrue(s.reachedPageEnd)
        assertEquals(EmbeddedSearchSession.State.PARTIAL_RESULTS,s.state)
        assertNull(s.pageError)
        assertEquals(listOf(pageHit(1)),s.hits)
        s.clear();assertNull(s.pageError);assertTrue(s.hits.isEmpty())
    }
    @Test fun duplicateOnlyPageStopsAndFivePagesBoundMemory(){
        val s=EmbeddedSearchSession()
        val first=s.begin("https://a.org/search","query","en")
        assertTrue(s.complete(first,listOf(pageHit(1))))
        assertTrue(s.complete(requireNotNull(s.beginMore(first.endpoint,first.query,first.language)),listOf(pageHit(1))))
        assertTrue(s.reachedPageEnd);assertFalse(s.canLoadMore)
        val fresh=s.begin(first.endpoint,first.query,first.language)
        assertTrue(s.complete(fresh,(1..10).map(::pageHit)))
        for(page in 2..5){
            val next=requireNotNull(s.beginMore(first.endpoint,first.query,first.language))
            assertEquals(page,next.page)
            assertTrue(s.complete(next,((page-1)*10+1..page*10).map(::pageHit)))
        }
        assertEquals(50,s.hits.size);assertFalse(s.canLoadMore);assertTrue(s.reachedPageEnd)
        s.clear();assertFalse(s.reachedPageEnd);assertFalse(s.cancelMore())
    }
    @Test fun errorsAndEmptyAreNotPersistedAcrossQueries(){
        val session=EmbeddedSearchSession()
        val first=session.begin("https://a.org/search","one","ru")
        assertTrue(session.complete(first,emptyList(),EmbeddedSearchSession.State.LIMITED))
        assertEquals(EmbeddedSearchSession.State.LIMITED,session.state)
        session.clear()
        assertFalse(session.matches(first.endpoint,first.query))
        assertEquals(EmbeddedSearchSession.State.IDLE,session.state)
        val next=session.begin(first.endpoint,"two","en")
        assertTrue(session.complete(next,emptyList()))
        assertEquals(EmbeddedSearchSession.State.EMPTY,session.state)
    }
}
