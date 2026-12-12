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
        realSearchUi(endpoint){query,language,page,options->search(query,language,page,options)}
        inst.sendStatus(2,Bundle().apply{putString("stream","\nDP_SEARXNG_ANDROID_UI_PASS\n")})
        val error=search("dp error fixture")
        assertTrue(error.hits.isEmpty());assertTrue(error.partial)
        inst.sendStatus(2,Bundle().apply{putString("stream","\nDP_SEARXNG_ANDROID_PASS\n")})
    }

    /** Actual Activity, gesture, adapter and transport; the only injected
     * boundary is the client with its ephemeral test-only TLS context. */
    private fun realSearchUi(endpoint:String,client:(String,String,Int,EmbeddedSearchOptions)->EmbeddedSearchResponse){
        val inst=InstrumentationRegistry.getInstrumentation()
        val ctx=inst.targetContext
        val prefs=ctx.getSharedPreferences("contact_search",android.content.Context.MODE_PRIVATE)
        val settings=mapOf("mode" to "WEB","embeddedWebEndpoint" to endpoint,
            "embeddedWebCategory" to "NEWS","embeddedWebPeriod" to "MONTH","embeddedWebSafeSearch" to "STRICT")
        val old=settings.keys.associateWith{prefs.getString(it,null)}
        val calls=java.util.concurrent.CopyOnWriteArrayList<Pair<String,Int>>()
        val query="русский & Kotlin"
        val options=EmbeddedSearchOptions(EmbeddedPeriod.MONTH,EmbeddedSafeSearch.STRICT,EmbeddedCategory.NEWS)
        try{
            check(prefs.edit().apply{for((key,value) in settings)putString(key,value)}.commit())
            HomeGestureTest().exercise(false){home->
                val field=home.findViewById<android.widget.EditText>(R.id.search_query)
                val list=home.findViewById<android.widget.ListView>(R.id.search_results)
                fun items()=(0 until list.adapter.count).map{list.adapter.getItem(it)}
                fun click(predicate:(Any?)->Boolean){
                    inst.runOnMainSync{
                        val index=(0 until list.adapter.count).single{predicate(list.adapter.getItem(it))}
                        assertTrue(list.adapter.isEnabled(index))
                        assertTrue(list.performItemClick(android.view.View(home),index,list.adapter.getItemId(index)))
                    }
                }
                fun awaitRows(expected:List<String>,nextPage:Int?){
                    var ready=false
                    val deadline=android.os.SystemClock.uptimeMillis()+20000L
                    do{
                        inst.runOnMainSync{
                            val current=items()
                            ready=current.filterIsInstance<SearchRow.EmbeddedResult>().map{it.hit.url}==expected&&
                                current.filterIsInstance<SearchRow.EmbeddedMore>().singleOrNull()?.page==nextPage&&
                                current.none{it is SearchRow.EmbeddedStatus&&it.state==EmbeddedSearchSession.State.LOADING}
                        }
                        if(!ready)android.os.SystemClock.sleep(80)
                    }while(!ready&&android.os.SystemClock.uptimeMillis()<deadline)
                    assertTrue("Real SearXNG UI expected native rows and page $nextPage",ready)
                }
                inst.runOnMainSync{
                    home.embeddedWebClientForTest={url,text,language,page,requestOptions->
                        assertEquals(endpoint,url)
                        assertEquals(options,requestOptions)
                        calls.add(text to page)
                        client(text,language,page,requestOptions)
                    }
                    field.setText(query)
                }
                android.os.SystemClock.sleep(300)
                assertTrue("Typing must not send a request",calls.isEmpty())
                click{it===SearchRow.EmbeddedAction}
                awaitRows(listOf("https://example.test/news/1"),2)
                inst.runOnMainSync{
                    val current=items()
                    val hit=current.filterIsInstance<SearchRow.EmbeddedResult>().single().hit
                    assertTrue(hit.snippet.contains("query=$query"))
                    assertTrue(hit.snippet.contains("hours=720"))
                    assertTrue(hit.snippet.contains("filter=strict"))
                    val index=current.indexOfFirst{it is SearchRow.EmbeddedResult}
                    val view=list.adapter.getView(index,null,list) as android.widget.LinearLayout
                    assertEquals(hit.title,(view.getChildAt(0) as android.widget.TextView).text.toString())
                    assertTrue((view.getChildAt(1) as android.widget.TextView).text.toString().startsWith("example.test"))
                    assertEquals(hit.snippet,(view.getChildAt(2) as android.widget.TextView).text.toString())
                    val pageIndex=current.indexOfFirst{it is SearchRow.EmbeddedMore}
                    assertEquals(home.getString(R.string.search_embedded_more,2,5),
                        (list.adapter.getView(pageIndex,null,list) as android.widget.TextView).text.toString())
                    assertTrue(current.any{it is SearchRow.Web})
                    home.refreshSearchResults()
                }
                android.os.SystemClock.sleep(300)
                assertEquals(listOf(query to 1),calls.toList())
                click{it is SearchRow.EmbeddedMore&&it.page==2&&!it.retry}
                awaitRows(listOf("https://example.test/news/1","https://example.test/news/2"),3)
                assertEquals(listOf(query to 1,query to 2),calls.toList())
                inst.runOnMainSync{
                    assertTrue(items().filterIsInstance<SearchRow.EmbeddedResult>().all{
                        it.hit.snippet.contains("hours=720")&&it.hit.snippet.contains("filter=strict")
                    })
                    field.setText("dp empty fixture")
                    assertFalse(items().any{it is SearchRow.EmbeddedResult})
                }
                android.os.SystemClock.sleep(300)
                assertEquals(2,calls.size)
                click{it===SearchRow.EmbeddedAction}
                awaitRows(emptyList(),null)
                inst.runOnMainSync{
                    assertTrue(items().any{it is SearchRow.EmbeddedStatus&&it.state==EmbeddedSearchSession.State.EMPTY})
                    assertTrue(items().any{it is SearchRow.Web})
                    assertTrue(items().any{it===SearchRow.EmbeddedAction})
                    home.embeddedWebClientForTest=null
                }
                assertEquals(listOf(query to 1,query to 2,"dp empty fixture" to 1),calls.toList())
            }
        }finally{
            check(prefs.edit().apply{for((key,value) in old){if(value==null)remove(key)else putString(key,value)}}.commit())
        }
    }
}
