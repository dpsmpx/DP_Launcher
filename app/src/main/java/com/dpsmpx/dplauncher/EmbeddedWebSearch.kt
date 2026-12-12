// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import com.dpsmpx.dplauncher.core.EmbeddedSearchPolicy
import com.dpsmpx.dplauncher.core.EmbeddedWebHit
import com.dpsmpx.dplauncher.core.EmbeddedSearchResponse
import com.dpsmpx.dplauncher.core.EmbeddedRefinement
import com.dpsmpx.dplauncher.core.EmbeddedCategory
import com.dpsmpx.dplauncher.core.EmbeddedSearchSession.State
import org.json.JSONObject
import org.json.JSONTokener
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/** SearXNG documented JSON search API. No scraping, redirects, cookies,
 * embedded credentials, disk cache, automatic retries or query logs. */
internal object EmbeddedWebSearch{
    class Limited:IOException()
    class Forbidden:IOException()
    class Redirect:IOException()
    class InvalidResponse:IOException()
    fun failureState(error:Throwable):State=when(error){
        is Limited->State.LIMITED
        is Forbidden->State.FORBIDDEN
        is Redirect->State.REDIRECT
        is javax.net.ssl.SSLException->State.TLS_ERROR
        is java.net.SocketTimeoutException->State.TIMEOUT
        is InvalidResponse, is org.json.JSONException->State.INVALID_RESPONSE
        else->State.ERROR
    }
    fun search(endpoint:String,query:String,language:String,page:Int=1,excludedUrls:Set<String> = emptySet(),
        options:com.dpsmpx.dplauncher.core.EmbeddedSearchOptions=com.dpsmpx.dplauncher.core.EmbeddedSearchOptions.DEFAULT,
        connect:(URL)->HttpURLConnection={it.openConnection() as HttpsURLConnection}):EmbeddedSearchResponse{
        val safe=requireNotNull(EmbeddedSearchPolicy.endpoint(endpoint))
        val bytes=EmbeddedSearchPolicy.body(query,language,page,options).toByteArray(Charsets.UTF_8)
        val deadline=System.nanoTime()+15_000_000_000L
        fun active(){
            if(Thread.currentThread().isInterrupted)throw InterruptedException()
            if(System.nanoTime()-deadline>=0)throw java.net.SocketTimeoutException("Search deadline")
        }
        active()
        val connection=connect(URL(safe))
        try{
            connection.instanceFollowRedirects=false
            connection.useCaches=false
            connection.connectTimeout=6000
            connection.readTimeout=6000
            connection.requestMethod="POST"
            connection.doOutput=true
            connection.setRequestProperty("Accept","application/json")
            connection.setRequestProperty("Content-Type","application/x-www-form-urlencoded; charset=UTF-8")
            connection.setRequestProperty("Cache-Control","no-store")
            connection.setRequestProperty("Accept-Encoding","identity")
            connection.setFixedLengthStreamingMode(bytes.size)
            connection.outputStream.use{it.write(bytes)}
            active()
            val code=connection.responseCode
            if(code==429)throw Limited()
            if(code==401||code==403)throw Forbidden()
            if(code in 300..399)throw Redirect()
            if(code!=200)throw IOException("Search HTTP status")
            val media=connection.getHeaderField("Content-Type")?.substringBefore(';')?.trim()
                ?.lowercase(java.util.Locale.ROOT)
            if(media!=null&&media!="application/json"&&
                !(media.startsWith("application/")&&media.endsWith("+json")))throw InvalidResponse()
            val encoding=connection.getHeaderField("Content-Encoding")?.trim()
            if(!encoding.isNullOrEmpty()&&!encoding.equals("identity",true))throw InvalidResponse()
            if(connection.contentLengthLong>EmbeddedSearchPolicy.MAX_BYTES)throw InvalidResponse()
            val data=connection.inputStream.use{input->
                val out=ByteArrayOutputStream()
                val buffer=ByteArray(8192)
                while(true){
                    active()
                    val n=input.read(buffer)
                    if(n<0)break
                    if(n==0||n>EmbeddedSearchPolicy.MAX_BYTES-out.size())throw InvalidResponse()
                    out.write(buffer,0,n)
                }
                try{
                    Charsets.UTF_8.newDecoder()
                        .onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT)
                        .decode(ByteBuffer.wrap(out.toByteArray())).toString()
                }catch(_:CharacterCodingException){throw InvalidResponse()}
            }
            active()
            return try{parse(data,query,excludedUrls)}catch(_:org.json.JSONException){throw InvalidResponse()}
        }finally{connection.disconnect()}
    }
    internal fun parse(raw:String,original:String="",excludedUrls:Set<String> = emptySet()):EmbeddedSearchResponse{
        if(raw.length>EmbeddedSearchPolicy.MAX_BYTES||
            raw.any{it<' '&&it!='\t'&&it!='\n'&&it!='\r'})throw InvalidResponse()
        val tokener=JSONTokener(raw.removePrefix("\uFEFF"))
        val root=tokener.nextValue() as? JSONObject?:throw InvalidResponse()
        // Android's JSON parser is permissive; never accept an extra document
        // or trailing non-JSON data after the top-level object.
        while(true){
            val next=tokener.next()
            if(next=='\u0000')break
            if(next!=' '&&next!='\t'&&next!='\r'&&next!='\n')throw InvalidResponse()
        }
        val entries=root.getJSONArray("results")
        // SearXNG reports unavailable engines as [engine, translated error]
        // tuples. A nonempty array means possible incomplete coverage. Unknown
        // or missing metadata is tolerated; no raw diagnostics reach the UI.
        val partial=(root.optJSONArray("unresponsive_engines")?.length()?:0)>0
        // Previously accepted URLs must not consume this page's display quota.
        val seen=HashSet<String>(excludedUrls)
        val hits=ArrayList<EmbeddedWebHit>()
        for(i in 0 until minOf(entries.length(),200)){
            val item=entries.optJSONObject(i)?:continue
            val url=EmbeddedSearchPolicy.resultUrl(item.opt("url") as? String?:continue)?:continue
            val title=EmbeddedSearchPolicy.display(item.opt("title") as? String?:"",180)
            if(title.isBlank()||!seen.add(url))continue
            val snippet=EmbeddedSearchPolicy.display(item.opt("content") as? String?:"",420)
            val category=EmbeddedCategory.fromWire(item.opt("category") as? String)
            val day=EmbeddedSearchPolicy.publishedDay(item.opt("pubdate") as? String)
                ?:EmbeddedSearchPolicy.publishedDay(item.opt("publishedDate") as? String)
            hits.add(EmbeddedWebHit(title,url,snippet,category,day))
            if(hits.size==EmbeddedSearchPolicy.LIMIT)break
        }
        // Corrections first, then suggestions. Optional metadata is never
        // required for valid results. Bound scanning independently per array.
        val candidates=ArrayList<EmbeddedRefinement>()
        for((key,correction) in listOf("corrections" to true,"suggestions" to false)){
            val array=root.optJSONArray(key)?:continue
            for(i in 0 until minOf(array.length(),64)){
                val value=array.opt(i) as? String?:continue
                candidates.add(EmbeddedRefinement(value,correction))
            }
        }
        return EmbeddedSearchResponse(hits,partial,EmbeddedSearchPolicy.refinements(original,candidates))
    }
}
