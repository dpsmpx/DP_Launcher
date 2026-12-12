// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import java.net.URI
import java.net.URLEncoder

/** Fixed HTTPS providers. Stored identifiers are independent of UI language. */
internal enum class WebSearchEngine(val displayName:String,val endpoint:String){
    GOOGLE("Google","https://www.google.com/search?q="),
    YANDEX("Яндекс","https://yandex.ru/search/?text="),
    BING("Bing","https://www.bing.com/search?q="),
    DUCKDUCKGO("DuckDuckGo","https://duckduckgo.com/?q="),
    BRAVE("Brave Search","https://search.brave.com/search?q=");
    companion object{
        fun fromStored(value:String?)=entries.firstOrNull{it.name==value} ?: GOOGLE
    }
}
internal data class PhoneHit(val name:String,val number:String)
internal object SearchSources{
    private fun digits(s:String)=s.filter{it in '0'..'9'}
    private val spaces=Regex("\\s+")
    private val words=Regex("[^\\p{L}\\p{N}]+")
    /** Prepare the query once, not once for every phone row. */
    class Prepared internal constructor(query:String){
        private val q=SearchMatcher.normalize(query)
        private val phoneQuery=digits(q)
        private val phoneSearch=phoneQuery.length>=2&&q.all{it in "0123456789+()- ."}
        private val latinQuery=SearchMatcher.latin(q)
        private val terms=q.split(spaces).filter{it.isNotBlank()}
        private val latinTerms=terms.map{SearchMatcher.latin(it)}
        fun rank(hit:PhoneHit):Int?{
            if(q.isBlank())return null
            val name=SearchMatcher.normalize(hit.name)
            if(name==q)return 0
            if(phoneSearch&&digits(hit.number)==phoneQuery)return 0
            if(name.startsWith(q))return 1
            if(q in name)return 2
            val nameTerms=if(terms.size>1)name.split(words) else emptyList()
            if(terms.size>1&&terms.all{term->nameTerms.any{it.startsWith(term)}})return 2
            if(latinQuery.isNotBlank()&&SearchMatcher.latin(name).contains(latinQuery))return 3
            if(terms.size>1&&latinTerms.all{it.isNotBlank()}){
                val latinNameTerms=nameTerms.map{SearchMatcher.latin(it)}
                if(latinTerms.all{term->latinNameTerms.any{it.startsWith(term)}})return 3
            }
            if(phoneSearch&&digits(hit.number).contains(phoneQuery))return 4
            return null
        }
    }
    fun prepare(query:String)=Prepared(query)
    fun rank(hit:PhoneHit,query:String)=prepare(query).rank(hit)

    /** The result buffer never exceeds the display limit, including duplicate handling.
     * Ordering is deterministic even when a provider returns the same number in several formats.
     */
    class TopContacts(query:String,private val limit:Int=ContactResultLimits.INITIAL,private val excluded:(PhoneHit)->Boolean={false}){
        private data class Ranked(val rank:Int,val hit:PhoneHit,val number:String)
        private val prepared=prepare(query)
        private val order=compareBy<Ranked>({it.rank},{it.hit.name},{it.hit.number})
        private val top=java.util.TreeSet(order)
        private val byKey=HashMap<Pair<String,String>,Ranked>()
        var moreMatches=false
            private set
        init{require(limit in 1..ContactResultLimits.MAX)}
        fun offer(hit:PhoneHit){
            val normalizedNumber=dialNumber(hit.number) ?: return
            val rank=prepared.rank(hit) ?: return
            if(excluded(hit))return
            val key=hit.name to normalizedNumber
            val candidate=Ranked(rank,hit,normalizedNumber)
            val old=byKey[key]
            if(old!=null){
                if(order.compare(candidate,old)>=0)return
                top.remove(old)
            }else if(top.size==limit){
                // A new eligible key beyond a full buffer proves that at
                // least one distinct matching row could not be displayed.
                moreMatches=true
                val worst=top.last()
                if(order.compare(candidate,worst)>=0)return
                top.remove(worst)
                byKey.remove(worst.hit.name to worst.number)
            }
            top.add(candidate)
            byKey[key]=candidate
        }
        fun results()=top.map{it.hit}
    }
    fun dialNumber(number:String):String?{
        val raw=number.trim()
        if(raw.isEmpty()||raw.length>80||raw.any{it !in "0123456789+()- ."})return null
        val digits=digits(raw)
        if(digits.isEmpty()||digits.length>32||raw.count{it=='+'}>1||('+' in raw&&!raw.startsWith('+')))return null
        return (if(raw.startsWith('+'))"+" else "")+digits
    }
    fun google(query:String)=web(query,WebSearchEngine.GOOGLE)
    fun web(query:String,engine:WebSearchEngine):String?{
        val q=query.trim()
        if(q.isEmpty()||q.length>2048||q.any{it.isISOControl()})return null
        return engine.endpoint+URLEncoder.encode(q,"UTF-8")
    }
    fun direct(query:String):String?{
        val q=query.trim()
        if(!q.startsWith("http://",true)&&!q.startsWith("https://",true)&&
            !q.substringBefore('/').substringBefore('?').contains('.'))return null
        val url=WebLink.normalize(q) ?: return null
        val host=runCatching{URI(url).host}.getOrNull() ?: return null
        if(!q.contains("://")&&!host.contains('.'))return null
        return url
    }
}
