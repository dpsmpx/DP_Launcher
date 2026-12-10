// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import java.util.Locale
import java.text.Normalizer

object SearchMatcher {
    private val ru="йцукенгшщзхъфывапролджэячсмитьбю"
    private val en="qwertyuiop[]asdfghjkl;'zxcvbnm,."
    private val translit=mapOf('а' to "a",'б' to "b",'в' to "v",'г' to "g",'д' to "d",'е' to "e",'ж' to "zh",'з' to "z",'и' to "i",'й' to "y",'к' to "k",'л' to "l",'м' to "m",'н' to "n",'о' to "o",'п' to "p",'р' to "r",'с' to "s",'т' to "t",'у' to "u",'ф' to "f",'х' to "kh",'ц' to "ts",'ч' to "ch",'ш' to "sh",'щ' to "shch",'ъ' to "",'ы' to "y",'ь' to "",'э' to "e",'ю' to "yu",'я' to "ya")
    fun normalize(s:String)=Normalizer.normalize(s.trim().lowercase(Locale.ROOT).replace('ё','е'),Normalizer.Form.NFKC)
    fun latin(s:String)=buildString{normalize(s).forEach{append(translit[it] ?: it.toString())}}
    fun keyboard(s:String,from:String,to:String)=buildString{s.forEach{c->val i=from.indexOf(c);append(if(i>=0)to[i] else c)}}
    private val words=Regex("[^\\p{L}\\p{N}]+")
    private class Term(val text:String){
        // Most label prefixes never need token splitting. Publication keeps
        // a Prepared index safe for independent readers of the same snapshot.
        private val tokens by lazy(LazyThreadSafetyMode.PUBLICATION){text.split(words)}
        fun rank(q:String):Int?=when{
            text==q->0
            text.startsWith(q)->2
            q !in text->null
            tokens.any{it.startsWith(q)}->3
            else->4
        }
    }
    private fun term(s:String)=Term(s)
    private class Indexed(val entry:Entry,val name:Term,val aliases:List<Term>,extended:Boolean,packageName:String?){
        val latin:List<Term> by lazy(LazyThreadSafetyMode.PUBLICATION){
            if(!extended)emptyList()else (listOf(name)+aliases).map{original->
                val converted=SearchMatcher.latin(original.text)
                if(converted==original.text)original else term(converted)
            }
        }
        val pkg:Term? by lazy(LazyThreadSafetyMode.PUBLICATION){packageName?.let{term(normalize(it))}}
    }
    class Prepared internal constructor(entries:List<Entry>,aliases:Map<String,List<String>>,private val extended:Boolean){
        private val index=entries.asSequence().filter{it.kind!=Kind.FOLDER}.map{e->
            val name=term(normalize(e.label))
            val a=aliases[e.id].orEmpty().map(::normalize).distinct().map(::term)
            val pkg=when{
                e.kind!=Kind.APP->null
                e.id.startsWith(ProfileIdentity.PERSONAL)->e.id.removePrefix(ProfileIdentity.PERSONAL)
                ProfileIdentity.secondary(e.id)->e.id.substringAfterLast(':')
                else->null
            }
            Indexed(e,name,a,extended,pkg)
        }.sortedWith(compareBy<Indexed>({it.name.text},{it.entry.id})).toList()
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
                var best=Int.MAX_VALUE
                fun accept(rank:Int?){if(rank!=null&&rank<best)best=rank}
                accept(item.name.rank(q))
                // Each later rank band is strictly weaker than the preceding one.
                // Exact label (0) and exact alias (1) cannot be improved by aliases.
                if(best>1)for(a in item.aliases){
                    accept(a.rank(q)?.let{if(it==0)1 else it+1})
                    if(best==1)break
                }
                if(extended&&best>=10){
                    for(v in alternate){
                        accept(item.name.rank(v)?.plus(10))
                        if(best==10)break
                        for(a in item.aliases){
                            accept(a.rank(v)?.plus(10))
                            if(best==10)break
                        }
                        if(best==10)break
                    }
                    if(best>=20&&latinQuery.isNotEmpty())for(a in item.latin){
                        accept(a.rank(latinQuery)?.plus(20))
                        if(best==20)break
                    }
                }
                if(best>=30&&q.length>=2)accept(item.pkg?.rank(q)?.plus(30))
                if(best!=Int.MAX_VALUE){
                    val bucket=buckets[best] ?: ArrayList<Entry>().also{buckets[best]=it}
                    bucket.add(item.entry)
                }
            }
            return buildList{for(bucket in buckets)if(bucket!=null)addAll(bucket)}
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
