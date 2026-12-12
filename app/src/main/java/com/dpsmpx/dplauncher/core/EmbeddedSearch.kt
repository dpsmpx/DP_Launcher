// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import java.net.URI
import java.net.URLEncoder
import java.util.Locale

internal data class EmbeddedWebHit(val title:String,val url:String,val snippet:String,
    val category:EmbeddedCategory?=null,val publishedDay:String?=null){
    val host:String get()=URI(url).host.orEmpty()
}
/** Only normalized result rows and a non-identifying upstream warning.
 * Raw engine names, diagnostics and server metadata are never retained. */
internal data class EmbeddedRefinement(val query:String,val correction:Boolean)
internal data class EmbeddedSearchResponse(val hits:List<EmbeddedWebHit>,val partial:Boolean=false,
    val refinements:List<EmbeddedRefinement> = emptyList())

internal enum class EmbeddedPeriod(val wire:String?){
    ANY(null), DAY("day"), MONTH("month"), YEAR("year");
    companion object{
        fun fromStored(raw:String?)=entries.firstOrNull{it.name==raw}?:ANY
    }
}
internal enum class EmbeddedSafeSearch(val wire:Int){
    OFF(0), MODERATE(1), STRICT(2);
    companion object{
        fun fromStored(raw:String?)=entries.firstOrNull{it.name==raw}?:MODERATE
    }
}
/** Fixed upstream category identifiers, independent of the UI locale. */
internal enum class EmbeddedCategory(val wire:String){
    GENERAL("general"), NEWS("news"), IMAGES("images"), VIDEOS("videos"),
    MUSIC("music"), SCIENCE("science"), IT("it");
    companion object{
        fun fromStored(raw:String?)=entries.firstOrNull{it.name==raw}?:GENERAL
        fun fromWire(raw:String?)=entries.firstOrNull{it.wire==raw}
    }
}
internal data class EmbeddedSearchOptions(
    val period:EmbeddedPeriod=EmbeddedPeriod.ANY,
    val safeSearch:EmbeddedSafeSearch=EmbeddedSafeSearch.MODERATE,
    val category:EmbeddedCategory=EmbeddedCategory.GENERAL
){
    companion object{val DEFAULT=EmbeddedSearchOptions()}
}

internal object EmbeddedSearchPolicy{
    const val LIMIT=10
    const val MAX_PAGES=5
    const val TOTAL_LIMIT=LIMIT*MAX_PAGES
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
        // Corrections have priority across pages as well as within a single
        // response. A later correction may replace an earlier suggestion.
        for(correction in listOf(true,false)){
            for(item in candidates){
                if(item.correction!=correction)continue
                val safe=refinement(item.query)?:continue
                if(!seen.add(safe.lowercase(Locale.ROOT)))continue
                accepted.add(EmbeddedRefinement(safe,correction))
                if(accepted.size==REFINEMENT_LIMIT)return accepted
            }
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
    fun body(query:String,language:String,page:Int=1,options:EmbeddedSearchOptions=EmbeddedSearchOptions.DEFAULT):String{
        require(page in 1..MAX_PAGES)
        val safe=requireNotNull(this.query(query))
        return buildString{
            append("q=").append(URLEncoder.encode(safe,"UTF-8"))
            append("&format=json&categories=").append(options.category.wire)
            append("&language=").append(EmbeddedSearchPolicy.language(language))
            append("&safesearch=").append(options.safeSearch.wire)
            options.period.wire?.let{append("&time_range=").append(it)}
            if(page!=1)append("&pageno=").append(page)
        }
    }
    /** Display only a verified calendar day from an optional upstream date.
     * Do not interpret relative text, timezone or arbitrary markup. */
    fun publishedDay(raw:String?):String?{
        if(raw==null||raw.length !in 10..64)return null
        if(raw.length>10&&raw[10]!='T'&&raw[10]!=' ')return null
        val day=raw.take(10)
        if(!day.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")))return null
        val y=day.substring(0,4).toInt()
        val m=day.substring(5,7).toInt()
        val d=day.substring(8,10).toInt()
        val max=when(m){
            2->if(y%4==0&&(y%100!=0||y%400==0))29 else 28
            4,6,9,11->30
            1,3,5,7,8,10,12->31
            else->0
        }
        return day.takeIf{y>0&&d in 1..max}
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
    class Request(val endpoint:String,val query:String,val language:String,val page:Int=1,
        val options:EmbeddedSearchOptions=EmbeddedSearchOptions.DEFAULT)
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
    var loadedPage=0
        private set
    var pageError:State?=null
        private set
    private var partial=false
    private var exhausted=false
    val isLoadingMore:Boolean get()=state==State.LOADING&&(request?.page?:1)>1
    val canLoadMore:Boolean get()=state!=State.LOADING&&loadedPage in 1 until EmbeddedSearchPolicy.MAX_PAGES&&
        hits.isNotEmpty()&&!exhausted
    val nextPage:Int? get()=if(canLoadMore)loadedPage+1 else null
    val reachedPageEnd:Boolean get()=loadedPage>1&&(exhausted||loadedPage>=EmbeddedSearchPolicy.MAX_PAGES)
    private fun settledState():State=when{
        partial&&hits.isEmpty()->State.PARTIAL_EMPTY
        partial->State.PARTIAL_RESULTS
        hits.isEmpty()->State.EMPTY
        else->State.RESULTS
    }
    fun begin(endpoint:String,query:String,language:String,options:EmbeddedSearchOptions=EmbeddedSearchOptions.DEFAULT):Request{
        clear()
        val next=Request(endpoint,query,language,options=options)
        request=next;state=State.LOADING
        return next
    }
    fun beginMore(endpoint:String,query:String,language:String,options:EmbeddedSearchOptions=EmbeddedSearchOptions.DEFAULT):Request?{
        val page=nextPage?:return null
        if(!matches(endpoint,query,options)||request?.language!=language)return null
        val next=Request(endpoint,query,language,page,options)
        request=next;pageError=null;state=State.LOADING
        return next
    }
    fun cancelMore():Boolean{
        if(!isLoadingMore)return false
        // Leave the prior pages intact and invalidate the cancelled token.
        val old=requireNotNull(request)
        request=Request(old.endpoint,old.query,old.language,loadedPage,old.options)
        pageError=null;state=settledState()
        return true
    }
    fun matches(endpoint:String,query:String,options:EmbeddedSearchOptions=EmbeddedSearchOptions.DEFAULT)=
        request?.let{it.endpoint==endpoint&&it.query==query&&it.options==options}==true
    fun complete(token:Request,results:List<EmbeddedWebHit>,error:State?=null):Boolean=
        complete(token,EmbeddedSearchResponse(results),error)
    fun complete(token:Request,response:EmbeddedSearchResponse,error:State?=null):Boolean{
        if(request!==token||state!=State.LOADING)return false
        require(error==null||error.isFailure)
        if(error!=null){
            if(token.page>1){
                pageError=error;state=settledState()
            }else{
                state=error
            }
            return true
        }
        val seen=hits.mapTo(HashSet()){it.url}
        val added=response.hits.asSequence().filter{seen.add(it.url)}
            .take(EmbeddedSearchPolicy.LIMIT).toList()
        // A partially failed upstream page without new links is not evidence
        // that pagination is exhausted. Preserve the committed pages and retry
        // the same page only after another explicit user action.
        if(token.page>1&&response.partial&&added.isEmpty()){
            pageError=State.PARTIAL_EMPTY
            state=settledState()
            return true
        }
        hits=(hits+added).take(EmbeddedSearchPolicy.TOTAL_LIMIT)
        refinements=EmbeddedSearchPolicy.refinements(token.query,refinements+response.refinements)
        partial=partial||response.partial
        exhausted=added.isEmpty()
        loadedPage=token.page
        pageError=null
        state=settledState()
        return true
    }
    fun clear(){
        request=null;hits=emptyList();refinements=emptyList();state=State.IDLE
        loadedPage=0;pageError=null;partial=false;exhausted=false
    }
}
