// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.os.Bundle
import android.util.Base64
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.*
import java.io.ByteArrayInputStream
import java.net.Proxy
import java.security.KeyStore
import java.security.cert.CertificateFactory
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.TrustManagerFactory
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Real SearXNG over HTTPS via the disposable host bridge. No change to
 * production trust or hostname verification; this certificate lives in test RAM. */
@RunWith(AndroidJUnit4::class)
class EmbeddedRealSearxngTest {
    @Test fun realServerContract(){
        val inst=InstrumentationRegistry.getInstrumentation()
        val args=InstrumentationRegistry.getArguments()
        val port=args.getString("dpSearxngPort")
        assumeTrue("Dedicated isolated SearXNG lab not requested",port!=null)
        assertEquals("true",args.getString("dpDisposable"))
        assertTrue("Real SearXNG lab requires an emulator",android.os.Build.HARDWARE in listOf("ranchu","goldfish")||android.os.Build.FINGERPRINT.startsWith("generic"))
        assertEquals(android.os.UserHandle.getUserHandleForUid(0),android.os.Process.myUserHandle())
        val n=requireNotNull(port).toInt()
        require(n in 1..65535)
        val der=Base64.decode(requireNotNull(args.getString("dpSearxngCert")),Base64.DEFAULT)
        val certificate=CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(der))
        val trust=KeyStore.getInstance(KeyStore.getDefaultType()).apply{
            load(null,null);setCertificateEntry("disposable",certificate)
        }
        val managers=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply{init(trust)}
        val factory=SSLContext.getInstance("TLS").apply{init(null,managers.trustManagers,null)}.socketFactory
        val endpoint="https://127.0.0.1:$n/search"
        val rejected=runCatching{
            EmbeddedWebSearch.search(endpoint,"dp launcher fixture","en"){
                it.openConnection(Proxy.NO_PROXY) as HttpsURLConnection
            }
        }.exceptionOrNull()
        assertTrue("Default trust must reject ephemeral certificate",rejected is SSLException)
        fun search(query:String,language:String="en",page:Int=1,
            options:EmbeddedSearchOptions=EmbeddedSearchOptions.DEFAULT,
            excluded:Set<String> = emptySet())=EmbeddedWebSearch.search(endpoint,query,language,page,excluded,options){
            (it.openConnection(Proxy.NO_PROXY) as HttpsURLConnection).apply{sslSocketFactory=factory}
        }
        val first=search("dp launcher fixture")
        assertFalse(first.partial)
        assertEquals("https://example.test/general/1",first.hits.single().url)
        assertTrue(first.hits.single().snippet.contains("filter=moderate"))
        val strict=EmbeddedSearchOptions(EmbeddedPeriod.DAY,EmbeddedSafeSearch.STRICT)
        val second=search("русский & Kotlin","ru",2,strict)
        assertFalse(second.partial)
        assertEquals("https://example.test/general/2",second.hits.single().url)
        for(value in listOf("lang=ru","hours=24","filter=strict","query=русский & Kotlin")){
            assertTrue(value,second.hits.single().snippet.contains(value))
        }
        val news=search("dp launcher fixture",options=EmbeddedSearchOptions(
            EmbeddedPeriod.MONTH,EmbeddedSafeSearch.OFF,EmbeddedCategory.NEWS))
        assertEquals("https://example.test/news/1",news.hits.single().url)
        assertTrue(news.hits.single().snippet.contains("hours=720"))
        assertTrue(news.hits.single().snippet.contains("filter=none"))
        val last=search("dp launcher fixture",page=5,options=EmbeddedSearchOptions(EmbeddedPeriod.YEAR,EmbeddedSafeSearch.MODERATE),
            excluded=setOf(first.hits.single().url))
        assertFalse(last.partial)
        assertEquals("https://example.test/general/5",last.hits.single().url)
        assertTrue(last.hits.single().snippet.contains("hours=8760"))
        assertTrue(last.hits.single().snippet.contains("filter=moderate"))
        val duplicate=search("dp launcher fixture",excluded=setOf(first.hits.single().url))
        assertTrue(duplicate.hits.isEmpty());assertFalse(duplicate.partial)
        val empty=search("dp empty fixture")
        assertTrue(empty.hits.isEmpty());assertFalse(empty.partial)
        val error=search("dp error fixture")
        assertTrue(error.hits.isEmpty());assertTrue(error.partial)
        inst.sendStatus(2,Bundle().apply{putString("stream","\nDP_SEARXNG_ANDROID_PASS\n")})
    }
}
