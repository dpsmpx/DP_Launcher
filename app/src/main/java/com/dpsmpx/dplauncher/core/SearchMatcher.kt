// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import java.util.Locale
import java.text.Normalizer

object SearchMatcher {
    private val ru="йцукенгшщзхъфывапролджэячсмитьбю"
    private val en="qwertyuiop[]asdfghjkl;'zxcvbnm,."
    private val translit=mapOf('а' to "a",'б' to "b",'в' to "v",'г' to "g",'д' to "d",'е' to "e",'ж' to "zh",'з' to "z",'и' to "i",'й' to "y",'к' to "k",'л' to "l",'м' to "m",'н' to "n",'о' to "o",'п' to "p",'р' to "r",'с' to "s",'т' to "t",'у' to "u",'ф' to "f",'х' to "kh",'ц' to "ts",'ч' to "ch",'ш' to "sh",'щ' to "shch",'ъ' to "",'ы' to "y",'ь' to "",'э' to "e",'ю' to "yu",'я' to "ya")
    fun normalize(s:String)=Normalizer.normalize(s.trim().lowercase(Locale.ROOT).replace('ё','е'),Normalizer.Form.NFKC)
    fun latin(s:String):String{
        // Keep the original normalization contract, including compatibility
        // characters that may change on a second normalization.
        val normalized=normalize(s)
        val first=normalized.indexOfFirst{it in translit}
        if(first<0)return normalized
        return buildString(normalized.length){
            append(normalized,0,first)
            for(i in first until normalized.length){
                val c=normalized[i]
                val mapped=translit[c]
                if(mapped==null)append(c)else append(mapped)
            }
        }
    }
    fun keyboard(s:String,from:String,to:String):String{
        val first=s.indexOfFirst{it in from}
        if(first<0)return s
        return buildString(s.length){
            append(s,0,first)
            for(i in first until s.length){
                val c=s[i];val index=from.indexOf(c)
                append(if(index>=0)to[index] else c)
            }
        }
    }
    private const val MISS=Int.MAX_VALUE
    private val words=Regex("[^\\p{L}\\p{N}]+")
    private class Term(val text:String){
        // Most label prefixes never need token splitting. Publication keeps
        // a Prepared index safe for independent readers of the same snapshot.
        private val tokens by lazy(LazyThreadSafetyMode.PUBLICATION){text.split(words)}
        val latinTerm:Term by lazy(LazyThreadSafetyMode.PUBLICATION){
            val converted=SearchMatcher.latin(text)
            if(converted==text)this else Term(converted)
        }
        fun rank(q:String):Int=when{
            text==q->0
            text.startsWith(q)->2
            q !in text->MISS
            tokens.any{it.startsWith(q)}->3
            else->4
        }
        fun band(q:String,offset:Int):Int{
            val score=rank(q)
            return if(score==MISS)MISS else score+offset
        }
    }
    private fun term(s:String)=Term(s)
    private class Indexed(val entry:Entry,val name:Term,val aliases:List<Term>,packageName:String?){
        val pkg:Term? by lazy(LazyThreadSafetyMode.PUBLICATION){packageName?.let{term(normalize(it))}}
    }
    class Prepared internal constructor(entries:List<Entry>,aliases:Map<String,List<String>>,private val extended:Boolean){
        private val index=ArrayList<Indexed>(entries.size).apply{
            for(e in entries){
                if(e.kind==Kind.FOLDER)continue
                val name=term(normalize(e.label))
                val raw=aliases[e.id].orEmpty()
                val a=if(raw.isEmpty())emptyList()else raw.map(::normalize).distinct().map(::term)
                val pkg=when{
                    e.kind!=Kind.APP->null
                    e.id.startsWith(ProfileIdentity.PERSONAL)->e.id.removePrefix(ProfileIdentity.PERSONAL)
                    ProfileIdentity.secondary(e.id)->e.id.substringAfterLast(':')
                    else->null
                }
                add(Indexed(e,name,a,pkg))
            }
            sortWith(compareBy<Indexed>({it.name.text},{it.entry.id}))
        }
        // Rank is bounded by the matching rules: direct/alias 0..5,
        // alternate keyboard 10..14, transliteration 20..24, package 30..34.
        // Ties already have the original normalized-name/id order.
        private val modeCache=SearchQueryCache()
        /** Cache only deterministic mode filters, never caller-provided predicates.
         * The cache belongs to this prepared snapshot and cannot outlive its aliases,
         * catalog, or extended-search setting in the Activity.
         */
        internal fun searchMode(query:String,mode:SearchMode):List<Entry>{
            val q=normalize(query)
            if(q.isEmpty()||mode==SearchMode.CONTACTS)return emptyList()
            return modeCache.getOrCompute(q,mode){searchNormalized(q,mode::allows)}
        }
        internal fun cachedQueries()=modeCache.size()
        fun search(query:String,allows:(Kind)->Boolean={true}):List<Entry>{
            return searchNormalized(normalize(query),allows)
        }
        private fun searchNormalized(q:String,allows:(Kind)->Boolean):List<Entry>{
            if(q.isEmpty())return emptyList()
            val latinQuery=if(extended)latin(q)else ""
            val alternate=if(extended&&q.length>=2)listOf(keyboard(q,ru,en),keyboard(q,en,ru)).filter{it!=q&&it.any(Char::isLetterOrDigit)}.distinct()else emptyList()
            val buckets=arrayOfNulls<MutableList<Entry>>(35)
            for(item in index){
                if(!allows(item.entry.kind))continue
                var best=item.name.rank(q)
                // Primitive scores avoid boxing and a captured mutable rank
                // per candidate. Later bands cannot improve a stronger match.
                if(best>1)for(a in item.aliases){
                    best=minOf(best,a.band(q,1))
                    if(best==1)break
                }
                if(extended&&best>=10){
                    for(v in alternate){
                        best=minOf(best,item.name.band(v,10))
                        if(best==10)break
                        for(a in item.aliases){
                            best=minOf(best,a.band(v,10))
                            if(best==10)break
                        }
                        if(best==10)break
                    }
                    if(best>=20&&latinQuery.isNotEmpty()){
                        val name=item.name.latinTerm
                        // An unchanged term with the same query was already
                        // evaluated in the stronger direct/alias band.
                        if(name!==item.name||latinQuery!=q)best=minOf(best,name.band(latinQuery,20))
                        if(best>20)for(a in item.aliases){
                            val converted=a.latinTerm
                            if(converted!==a||latinQuery!=q)best=minOf(best,converted.band(latinQuery,20))
                            if(best==20)break
                        }
                    }
                }
                if(best>=30&&q.length>=2)item.pkg?.let{best=minOf(best,it.band(q,30))}
                if(best!=MISS){
                    val bucket=buckets[best] ?: ArrayList<Entry>().also{buckets[best]=it}
                    bucket.add(item.entry)
                }
            }
            var count=0
            for(bucket in buckets)if(bucket!=null)count+=bucket.size
            if(count==0)return emptyList()
            return buildList(count){for(bucket in buckets)if(bucket!=null)addAll(bucket)}
        }
    }
    fun prepare(entries:List<Entry>,aliases:Map<String,List<String>> = emptyMap(),extended:Boolean=true)=Prepared(entries,aliases,extended)
    fun search(query:String,entries:List<Entry>,aliases:Map<String,List<String>> = emptyMap(),extended:Boolean=true):List<Entry> =
        prepare(entries,aliases,extended).search(query)
}

/** Bounded in-memory LRU of local search results. Never persists query text or
 * caches contact/network data. Both entry references and key lengths are bounded.
 * Computing outside the monitor allows independent Prepared readers to proceed.
 */
internal class SearchQueryCache(
    private val maxQueries:Int=8,
    private val maxReferences:Int=4096,
    private val maxQueryLength:Int=256
){
    init{require(maxQueries>0&&maxReferences>0&&maxQueryLength>0)}
    private data class Key(val query:String,val mode:SearchMode)
    private val cache=LinkedHashMap<Key,List<Entry>>(16,0.75f,true)
    private var references=0
    @Synchronized fun size()=cache.size
    @Synchronized fun referenceCount()=references
    fun getOrCompute(query:String,mode:SearchMode,compute:()->List<Entry>):List<Entry>{
        if(query.isEmpty()||query.length>maxQueryLength)return compute()
        val key=Key(query,mode)
        synchronized(this){cache[key]?.let{return it}}
        val result=compute()
        if(result.size>maxReferences)return result
        // Do not expose a caller's mutable list through the cache.
        val frozen=buildList(result.size){addAll(result)}
        synchronized(this){
            // A concurrent reader may have filled the same key.
            cache[key]?.let{return it}
            while(cache.size>=maxQueries||references>maxReferences-frozen.size){
                val iterator=cache.entries.iterator()
                val oldest=iterator.next()
                references-=oldest.value.size
                iterator.remove()
            }
            cache[key]=frozen
            references+=frozen.size
        }
        return frozen
    }
}
