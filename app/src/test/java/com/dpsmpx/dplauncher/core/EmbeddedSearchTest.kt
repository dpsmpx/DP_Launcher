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
