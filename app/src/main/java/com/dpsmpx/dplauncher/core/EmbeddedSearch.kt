// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import java.net.URI
import java.net.URLEncoder
import java.util.Locale

internal data class EmbeddedWebHit(val title:String,val url:String,val snippet:String){
    val host:String get()=URI(url).host.orEmpty()
}
/** Only normalized result rows and a non-identifying upstream warning.
 * Raw engine names, diagnostics and server metadata are never retained. */
internal data class EmbeddedRefinement(val query:String,val correction:Boolean)
internal data class EmbeddedSearchResponse(val hits:List<EmbeddedWebHit>,val partial:Boolean=false,
    val refinements:List<EmbeddedRefinement> = emptyList())

internal object EmbeddedSearchPolicy{
    const val LIMIT=10
    const val REFINEMENT_LIMIT=6
    const val REFINEMENT_LENGTH=160
    /** Server text must remain an editable search query, not a local command,
     * a direct link, a multiline value or an invisible formatting sequence. */
    fun refinement(raw:String):String?{
        if(raw.length !in 2..REFINEMENT_LENGTH||raw.any{
            it.isISOControl()||Character.getType(it)==Character.FORMAT.toInt()||
                it=='\u2028'||it=='\u2029'
        })return null
        val safe=query(raw)?:return null
        if(SearchMode.typedPrefix(safe)!=null||safe.contains("://"))return null
        return safe
    }
    fun refinements(original:String,candidates:Iterable<EmbeddedRefinement>):List<EmbeddedRefinement>{
        val seen=hashSetOf(original.trim().lowercase(Locale.ROOT))
        val accepted=ArrayList<EmbeddedRefinement>(REFINEMENT_LIMIT)
        for(item in candidates){
            val safe=refinement(item.query)?:continue
            if(!seen.add(safe.lowercase(Locale.ROOT)))continue
            accepted.add(EmbeddedRefinement(safe,item.correction))
            if(accepted.size==REFINEMENT_LIMIT)break
        }
        return accepted
    }
    // Fixed public diagnostic text; never use the current search field.
    const val PROBE_QUERY="SearXNG"
    const val MAX_BYTES=256*1024
    fun endpoint(raw:String):String?{
        val value=raw.trim()
        if(value.length !in 1..512||value.any{it.isISOControl()})return null
        return runCatching{
            val uri=URI(value)
            require(uri.scheme.equals("https",true)&&uri.host!=null&&uri.rawUserInfo==null&&
                uri.rawQuery==null&&uri.rawFragment==null&&(uri.port==-1||uri.port in 1..65535))
            val path=uri.rawPath.orEmpty().trimEnd('/')
            require(path.split('/').none{it=="."||it==".."}&&!path.contains('%'))
            val endpoint=if(path.endsWith("/search"))path else "$path/search"
            URI("https",null,uri.host,uri.port,endpoint,null,null).toASCIIString()
        }.getOrNull()
    }
    fun query(raw:String):String?=raw.trim().takeIf{it.length in 2..512&&it.none{c->c.isISOControl()}&&SearchSources.direct(it)==null}
    fun language(raw:String)=if(raw.lowercase(Locale.ROOT).startsWith("ru"))"ru" else "en"
    fun body(query:String,language:String):String{
        val safe=requireNotNull(this.query(query))
        return "q="+URLEncoder.encode(safe,"UTF-8")+"&format=json&categories=general&language="+this.language(language)+"&safesearch=1"
    }
    fun resultUrl(raw:String):String?{
        if(raw.length !in 1..2048||raw.any{it.isISOControl()})return null
        return runCatching{
            val uri=URI(raw)
            require(uri.scheme.equals("https",true)||uri.scheme.equals("http",true))
            require(uri.host!=null&&uri.rawUserInfo==null&&(uri.port==-1||uri.port in 1..65535))
            uri.toASCIIString()
        }.getOrNull()
    }
    fun display(raw:String,limit:Int):String=raw.take(limit*2)
        .map{if(it.isISOControl()||Character.getType(it)==Character.FORMAT.toInt())' ' else it}
        .joinToString("").replace(Regex("\\s+")," ").trim().take(limit)
}

/** Main-thread, one query, no persisted results. Identity prevents an old
 * completion (even with the same text) from replacing a newer request. */
internal class EmbeddedSearchSession{
    class Request(val endpoint:String,val query:String,val language:String)
    enum class State {
        IDLE, LOADING, RESULTS, EMPTY, PARTIAL_RESULTS, PARTIAL_EMPTY, ERROR, LIMITED, FORBIDDEN, REDIRECT, TLS_ERROR, TIMEOUT, INVALID_RESPONSE;
        val isFailure:Boolean get()=when(this){
            ERROR,LIMITED,FORBIDDEN,REDIRECT,TLS_ERROR,TIMEOUT,INVALID_RESPONSE->true
            else->false
        }
    }
    var state=State.IDLE
        private set
    var request:Request?=null
        private set
    var hits=emptyList<EmbeddedWebHit>()
        private set
    var refinements=emptyList<EmbeddedRefinement>()
        private set
    fun begin(endpoint:String,query:String,language:String):Request{
        val next=Request(endpoint,query,language)
        request=next;hits=emptyList();refinements=emptyList();state=State.LOADING
        return next
    }
    fun matches(endpoint:String,query:String)=request?.let{it.endpoint==endpoint&&it.query==query}==true
    fun complete(token:Request,results:List<EmbeddedWebHit>,error:State?=null):Boolean=
        complete(token,EmbeddedSearchResponse(results),error)
    fun complete(token:Request,response:EmbeddedSearchResponse,error:State?=null):Boolean{
        if(request!==token||state!=State.LOADING)return false
        require(error==null||error.isFailure)
        hits=if(error==null)response.hits.take(EmbeddedSearchPolicy.LIMIT)else emptyList()
        refinements=if(error==null)EmbeddedSearchPolicy.refinements(token.query,response.refinements)else emptyList()
        state=error?:when{
            response.partial&&hits.isEmpty()->State.PARTIAL_EMPTY
            response.partial->State.PARTIAL_RESULTS
            hits.isEmpty()->State.EMPTY
            else->State.RESULTS
        }
        return true
    }
    fun clear(){request=null;hits=emptyList();refinements=emptyList();state=State.IDLE}
}
