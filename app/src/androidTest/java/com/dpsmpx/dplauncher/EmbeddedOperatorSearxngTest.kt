// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.os.Bundle
import android.os.Build
import android.os.Process
import android.os.UserHandle
import android.util.Base64
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.EmbeddedSearchPolicy
import com.dpsmpx.dplauncher.core.EmbeddedSearchResponse
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Explicit opt-in; production TLS trust and transport, no endpoint or
 * result data in the diagnostic output. Never contacts a server in normal CI. */
@RunWith(AndroidJUnit4::class)
class EmbeddedOperatorSearxngTest {
    @Test fun operatorHttpsContract(){
        val inst=InstrumentationRegistry.getInstrumentation()
        val args=InstrumentationRegistry.getArguments()
        val encoded=args.getString("dpOperatorEndpoint")
        assumeTrue("Operator-owned HTTPS endpoint not supplied",encoded!=null)
        assertEquals("true",args.getString("dpDisposable"))
        assertTrue("Disposable emulator required",Build.HARDWARE in listOf("ranchu","goldfish")||
            Build.FINGERPRINT.startsWith("generic"))
        assertEquals(UserHandle.getUserHandleForUid(0),Process.myUserHandle())
        val raw=runCatching{
            requireNotNull(encoded).also{require(it.length<=2048)}
                .let{Base64.decode(it,Base64.URL_SAFE or Base64.NO_WRAP).toString(Charsets.UTF_8)}
        }.getOrNull()
        val endpoint=raw?.let(EmbeddedSearchPolicy::endpoint)
        assertNotNull("Invalid HTTPS endpoint",endpoint)
        fun report(message:String){
            inst.sendStatus(2,Bundle().apply{putString("stream","\n$message\n")})
        }
        fun check(id:String,query:String,lang:String,page:Int=1,excluded:Set<String> = emptySet()):EmbeddedSearchResponse{
            // Use the ordinary client and system trust store. Do not retry or
            // report exception text, URLs, credentials, query or returned data.
            val result=runCatching{EmbeddedWebSearch.search(requireNotNull(endpoint),query,lang,page,excluded)}
            val response=result.getOrElse{
                throw AssertionError("Operator case $id failed: ${EmbeddedWebSearch.failureState(it).name}")
            }
            report("DP_SEARXNG_OPERATOR_CASE id=$id results=${response.hits.size} partial=${response.partial}")
            assertTrue("Invalid result count",response.hits.size<=EmbeddedSearchPolicy.LIMIT)
            val urls=response.hits.map{it.url}
            assertEquals("Duplicate results",urls.size,urls.toSet().size)
            assertTrue("Unsafe or excluded result",urls.all{EmbeddedSearchPolicy.resultUrl(it)==it&&it !in excluded})
            return response
        }
        val first=check("general-en",EmbeddedSearchPolicy.PROBE_QUERY,"en")
        assertTrue("Default general search returned no usable results",first.hits.isNotEmpty())
        val russian=check("general-ru","язык Kotlin","ru")
        val second=check("page-2",EmbeddedSearchPolicy.PROBE_QUERY,"en",2,first.hits.mapTo(HashSet()){it.url})
        assertFalse("Upstream engine failures; operator acceptance incomplete",first.partial||russian.partial||second.partial)
        report("DP_SEARXNG_OPERATOR_PASS")
    }
}
