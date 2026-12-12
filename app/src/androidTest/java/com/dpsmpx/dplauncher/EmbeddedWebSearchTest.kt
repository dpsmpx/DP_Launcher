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
    private class Connection(url:URL,private val code:Int,private val body:ByteArray):HttpURLConnection(url){
        val sent=ByteArrayOutputStream()
        var closed=false
        var read=false
        override fun connect(){}
        override fun disconnect(){closed=true}
        override fun usingProxy()=false
        override fun getOutputStream()=sent
        override fun getResponseCode()=code
        override fun getContentLengthLong()=-1L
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
        assertEquals(10,results.size)
        assertEquals("First",results.first().title)
        assertEquals("Summary",results.first().snippet)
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
    @Test fun oversizeAndMalformedResponsesFailClosed(){
        for(body in listOf(ByteArray(EmbeddedSearchPolicy.MAX_BYTES+1),"""{"unexpected":[]}""".toByteArray())){
            lateinit var c:Connection
            assertTrue(runCatching{EmbeddedWebSearch.search("https://search.example.org","query","en"){
                Connection(it,200,body).also{v->c=v}
            }}.isFailure)
            assertTrue(c.closed)
        }
        assertTrue(EmbeddedWebSearch.parse("""{"results":[]}""").isEmpty())
    }
}
