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
        assertTrue(session.complete(token,EmbeddedSearchResponse(List(20){hit},true)))
        assertEquals(EmbeddedSearchSession.State.PARTIAL_RESULTS,session.state)
        assertEquals(EmbeddedSearchPolicy.LIMIT,session.hits.size)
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
