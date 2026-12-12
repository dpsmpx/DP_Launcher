// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dpsmpx.dplauncher.core.EmbeddedSearchPolicy
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EmbeddedWebSearchTest{
    private class Connection(url:URL,private val code:Int,private val body:ByteArray,
        private val headers:Map<String,String> = emptyMap()):HttpURLConnection(url){
        val sent=ByteArrayOutputStream()
        var closed=false
        var read=false
        override fun connect(){}
        override fun disconnect(){closed=true}
        override fun usingProxy()=false
        override fun getOutputStream()=sent
        override fun getResponseCode()=code
        override fun getContentLengthLong()=headers["Content-Length"]?.toLongOrNull()?:-1L
        override fun getHeaderField(name:String?)=headers.entries.firstOrNull{it.key.equals(name,true)}?.value
        override fun getInputStream():java.io.InputStream{read=true;return ByteArrayInputStream(body)}
    }
    @Test fun nativeResultsUsePostAndRejectUnsafeLinks(){
        val items=JSONArray().put(JSONObject().put("title","First").put("url","https://example.org/a").put("content","Summary"))
            .put(JSONObject().put("title","duplicate").put("url","https://example.org/a"))
            .put(JSONObject().put("title","unsafe").put("url","javascript:alert(1)"))
        repeat(20){i->items.put(JSONObject().put("title","Result $i").put("url","https://example.org/$i"))}
        lateinit var connection:Connection
        val results=EmbeddedWebSearch.search("https://search.example.org","русский & Kotlin","ru"){
            assertEquals("https://search.example.org/search",it.toString())
            Connection(it,200,JSONObject().put("results",items).toString().toByteArray()).also{c->connection=c}
        }
        assertEquals(10,results.hits.size)
        assertFalse(results.partial)
        assertEquals("First",results.hits.first().title)
        assertEquals("Summary",results.hits.first().snippet)
        assertEquals("POST",connection.requestMethod)
        assertFalse(connection.instanceFollowRedirects)
        assertFalse(connection.useCaches)
        assertTrue(connection.sent.toString("UTF-8").contains("%26+Kotlin"))
        assertTrue(connection.closed)
    }
    @Test fun redirectsAndRateLimitsDoNotReadResponseOrRetry(){
        for(code in listOf(302,403,429,500)){
            var calls=0
            lateinit var c:Connection
            val result=runCatching{EmbeddedWebSearch.search("https://search.example.org","query","en"){
                calls++;Connection(it,code,byteArrayOf()).also{v->c=v}
            }}
            assertTrue(result.isFailure)
            assertEquals(code==429,result.exceptionOrNull() is EmbeddedWebSearch.Limited)
            assertEquals(1,calls);assertFalse(c.read);assertTrue(c.closed)
        }
    }
    @Test fun distinguishesServerErrorsWithoutReadingBodies(){
        val expected=mapOf(301 to com.dpsmpx.dplauncher.core.EmbeddedSearchSession.State.REDIRECT,
            401 to com.dpsmpx.dplauncher.core.EmbeddedSearchSession.State.FORBIDDEN,
            403 to com.dpsmpx.dplauncher.core.EmbeddedSearchSession.State.FORBIDDEN,
            429 to com.dpsmpx.dplauncher.core.EmbeddedSearchSession.State.LIMITED,
            503 to com.dpsmpx.dplauncher.core.EmbeddedSearchSession.State.ERROR)
        for((code,state) in expected){
            lateinit var c:Connection
            val error=runCatching{EmbeddedWebSearch.search("https://search.example.org","query","en"){
                Connection(it,code,byteArrayOf()).also{v->c=v}
            }}.exceptionOrNull()
            assertEquals(state,EmbeddedWebSearch.failureState(requireNotNull(error)))
            assertTrue(c.closed);assertFalse(c.read)
        }
    }
    @Test fun distinguishesTlsTimeoutAndMalformedJson(){
        assertEquals(com.dpsmpx.dplauncher.core.EmbeddedSearchSession.State.TLS_ERROR,
            EmbeddedWebSearch.failureState(javax.net.ssl.SSLHandshakeException("fixture")))
        assertEquals(com.dpsmpx.dplauncher.core.EmbeddedSearchSession.State.TIMEOUT,
            EmbeddedWebSearch.failureState(java.net.SocketTimeoutException()))
        val error=runCatching{EmbeddedWebSearch.search("https://search.example.org","query","en"){
            Connection(it,200,"""{"wrong":[]}""".toByteArray())
        }}.exceptionOrNull()
        assertEquals(com.dpsmpx.dplauncher.core.EmbeddedSearchSession.State.INVALID_RESPONSE,
            EmbeddedWebSearch.failureState(requireNotNull(error)))
    }
    @Test fun incompatibleHeadersFailBeforeReading(){
        for(headers in listOf(mapOf("Content-Type" to "text/html"),
            mapOf("Content-Encoding" to "gzip"),
            mapOf("Content-Length" to (EmbeddedSearchPolicy.MAX_BYTES+1).toString()))){
            lateinit var c:Connection
            val error=runCatching{EmbeddedWebSearch.search("https://search.example.org","query","en"){
                Connection(it,200,"""{"results":[]}""".toByteArray(),headers).also{v->c=v}
            }}.exceptionOrNull()
            assertTrue(error is EmbeddedWebSearch.InvalidResponse)
            assertFalse(c.read);assertTrue(c.closed)
        }
    }
    @Test fun validJsonMediaTypesAndOptionalBomAreAccepted(){
        for(type in listOf("application/json; charset=utf-8","application/vnd.example+json")){
            val hits=EmbeddedWebSearch.search("https://search.example.org","query","en"){
                Connection(it,200,("\uFEFF"+"""{"results":[{"title":"Привет","url":"https://example.org"}]}"""+"\r\n").toByteArray(),
                    mapOf("Content-Type" to type,"Content-Encoding" to "identity"))
            }
            assertEquals("Привет",hits.hits.single().title)
        }
    }
    @Test fun malformedUtf8AndTrailingDataFailClosed(){
        val prefix="""{"results":[{"title":"""".toByteArray()
        val suffix="""","url":"https://example.org"}]}""".toByteArray()
        val invalid=listOf(prefix+byteArrayOf(0xc3.toByte(),0x28)+suffix,
            """{"results":[]}{}""".toByteArray(),"""{"results":[]}garbage""".toByteArray(),
            """{"results":[]}""".toByteArray()+byteArrayOf(0),"""[]""".toByteArray())
        for(bytes in invalid){
            lateinit var c:Connection
            val error=runCatching{EmbeddedWebSearch.search("https://search.example.org","query","en"){
                Connection(it,200,bytes).also{v->c=v}
            }}.exceptionOrNull()
            assertTrue("Invalid response: $error",error is EmbeddedWebSearch.InvalidResponse)
            assertTrue(c.closed)
        }
    }
    @Test fun nonStringAndUnsafeResultsNeverConsumeTheValidLimit(){
        val items=JSONArray().put(1).put(JSONObject().put("title",123).put("url","https://example.org/a"))
            .put(JSONObject().put("title","Unsafe").put("url","https://user:pass@example.org"))
            .put(JSONObject().put("title"," ").put("url","https://example.org/a"))
            .put(JSONObject().put("title","Valid").put("url","https://example.org/a").put("content",123))
        val hits=EmbeddedWebSearch.parse(JSONObject().put("results",items).toString())
        assertEquals(1,hits.hits.size);assertEquals("Valid",hits.hits.single().title);assertEquals("",hits.hits.single().snippet)
    }
    @Test fun upstreamFailureMetadataDoesNotDiscardValidRows(){
        val raw="""{"query":"fixture","results":[{"title":"Valid","url":"https://example.org"}],"unresponsive_engines":[["engine-a","timeout"],["engine-b","Suspended: CAPTCHA"]]}"""
        val response=EmbeddedWebSearch.search("https://search.example.org","query","en"){
            Connection(it,200,raw.toByteArray())
        }
        assertTrue(response.partial)
        assertEquals("Valid",response.hits.single().title)
    }
    @Test fun upstreamFailureMetadataIsOptionalAndDoesNotExposeRawMessages(){
        for(raw in listOf("""{"results":[]}""","""{"results":[],"unresponsive_engines":[]}""",
            """{"results":[],"unresponsive_engines":null}""","""{"results":[],"unresponsive_engines":"unexpected"}""")){
            val response=EmbeddedWebSearch.parse(raw)
            assertFalse(response.partial);assertTrue(response.hits.isEmpty())
        }
        for(raw in listOf("""{"results":[],"unresponsive_engines":[["engine","timeout"]]}""",
            """{"results":[],"unresponsive_engines":[null]}""")){
            val response=EmbeddedWebSearch.parse(raw)
            assertTrue(response.partial);assertTrue(response.hits.isEmpty())
        }
    }
    @Test fun optionalRefinementArraysPreserveCorrectionPriorityAndIgnoreUnsafeValues(){
        val raw="""{"results":[],"corrections":["query","Corrected query",42,"apps/ bank"],"suggestions":["corrected QUERY","https://example.org","related query",null],"unresponsive_engines":[["engine","timeout"]]}"""
        val response=EmbeddedWebSearch.search("https://search.example.org","query","en"){
            Connection(it,200,raw.toByteArray())
        }
        assertTrue(response.partial);assertTrue(response.hits.isEmpty())
        assertEquals(listOf(
            com.dpsmpx.dplauncher.core.EmbeddedRefinement("Corrected query",true),
            com.dpsmpx.dplauncher.core.EmbeddedRefinement("related query",false)),response.refinements)
    }
    @Test fun malformedOptionalRefinementsDoNotDiscardResults(){
        val response=EmbeddedWebSearch.parse("""{"results":[{"title":"Valid","url":"https://example.org"}],"corrections":{},"suggestions":"unknown"}""")
        assertEquals(1,response.hits.size);assertTrue(response.refinements.isEmpty())
    }
    @Test fun refinementScanIsBoundedPerArray(){
        val corrections=JSONArray()
        repeat(64){corrections.put(0)}
        corrections.put("not scanned")
        val root=JSONObject().put("results",JSONArray()).put("corrections",corrections)
            .put("suggestions",JSONArray().put("visible suggestion"))
        val response=EmbeddedWebSearch.parse(root.toString())
        assertEquals("visible suggestion",response.refinements.single().query)
    }
    @Test fun priorPageUrlsDoNotConsumeNewPageQuota(){
        val items=JSONArray()
        repeat(30){i->items.put(JSONObject().put("title","Hit $i").put("url","https://example.org/$i"))}
        val known=(0 until 15).map{"https://example.org/$it"}.toSet()
        val result=EmbeddedWebSearch.search("https://search.example.org","query","en",2,known){
            Connection(it,200,JSONObject().put("results",items).toString().toByteArray())
        }
        assertEquals((15 until 25).map{"https://example.org/$it"},result.hits.map{it.url})
    }
    @Test fun categoryRequestAndOptionalResultMetadataAreBounded(){
        lateinit var connection:Connection
        val category=com.dpsmpx.dplauncher.core.EmbeddedCategory.NEWS
        val options=com.dpsmpx.dplauncher.core.EmbeddedSearchOptions(category=category)
        val result=EmbeddedWebSearch.search("https://search.example.org","query","en",options=options){
            Connection(it,200,"""{"results":[{"title":"Article","url":"https://example.org/a","category":"news","pubdate":"2026-12-01 12:00:00+0000","img_src":"https://example.org/tracker"},{"title":"Other","url":"https://example.org/b","category":"unknown","pubdate":"2026-02-31"},{"title":"Paper","url":"https://example.org/c","publishedDate":"2024-02-29T12:00:00Z"}]}""".toByteArray()).also{v->connection=v}
        }
        assertEquals(3,result.hits.size)
        assertTrue(connection.sent.toString("UTF-8").contains("&categories=news&"))
        assertEquals(category,result.hits[0].category)
        assertEquals("2026-12-01",result.hits[0].publishedDay)
        assertNull(result.hits[1].category);assertNull(result.hits[1].publishedDay)
        assertEquals("2024-02-29",result.hits[2].publishedDay)
        assertTrue(connection.closed)
    }
    @Test fun transportUsesSelectedFiltersWithoutChangingQuery(){
        lateinit var connection:Connection
        val options=com.dpsmpx.dplauncher.core.EmbeddedSearchOptions(
            com.dpsmpx.dplauncher.core.EmbeddedPeriod.DAY,
            com.dpsmpx.dplauncher.core.EmbeddedSafeSearch.STRICT)
        val response=EmbeddedWebSearch.search("https://search.example.org","русский & Kotlin","ru",2,options=options){
            Connection(it,200,"""{"results":[]}""".toByteArray()).also{v->connection=v}
        }
        assertTrue(response.hits.isEmpty())
        assertEquals(EmbeddedSearchPolicy.body("русский & Kotlin","ru",2,options),connection.sent.toString("UTF-8"))
        assertTrue(connection.sent.toString("UTF-8").endsWith("&safesearch=2&time_range=day&pageno=2"))
        assertTrue(connection.closed)
    }
    @Test fun explicitPageUsesDocumentedPostParameter(){
        lateinit var connection:Connection
        val response=EmbeddedWebSearch.search("https://search.example.org","query","en",3){
            Connection(it,200,"""{"results":[{"title":"Page three","url":"https://example.org/3"}]}""".toByteArray()).also{v->connection=v}
        }
        assertEquals("Page three",response.hits.single().title)
        assertTrue(connection.sent.toString("UTF-8").endsWith("&pageno=3"))
        assertEquals("POST",connection.requestMethod);assertTrue(connection.closed)
        var calls=0
        assertTrue(runCatching{EmbeddedWebSearch.search("https://search.example.org","query","en",6){
            calls++;Connection(it,200,byteArrayOf())
        }}.isFailure)
        assertEquals(0,calls)
    }
    @Test fun oversizeAndMalformedResponsesFailClosed(){
        for(body in listOf(ByteArray(EmbeddedSearchPolicy.MAX_BYTES+1),"""{"unexpected":[]}""".toByteArray())){
            lateinit var c:Connection
            assertTrue(runCatching{EmbeddedWebSearch.search("https://search.example.org","query","en"){
                Connection(it,200,body).also{v->c=v}
            }}.isFailure)
            assertTrue(c.closed)
        }
        assertTrue(EmbeddedWebSearch.parse("""{"results":[]}""").hits.isEmpty())
    }
}
