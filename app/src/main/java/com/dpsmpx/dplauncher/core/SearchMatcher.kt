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
    private data class Term(val text:String,val tokens:List<String>){
        fun rank(q:String):Int?=when{
            text==q->0
            text.startsWith(q)->2
            tokens.any{it.startsWith(q)}->3
            q in text->4
            else->null
        }
    }
    private fun term(s:String)=Term(s,s.split(words))
    private data class Indexed(val entry:Entry,val name:Term,val aliases:List<Term>,val latin:List<Term>,val pkg:Term?)
    class Prepared internal constructor(entries:List<Entry>,aliases:Map<String,List<String>>,private val extended:Boolean){
        private val index=entries.map{e->
            val name=term(normalize(e.label))
            val a=aliases[e.id].orEmpty().map{term(normalize(it))}
            val pkg=when{
                e.kind!=Kind.APP->null
                e.id.startsWith(ProfileIdentity.PERSONAL)->e.id.removePrefix(ProfileIdentity.PERSONAL)
                ProfileIdentity.secondary(e.id)->e.id.substringAfterLast(':')
                else->null
            }
            Indexed(e,name,a,if(extended)(listOf(name)+a).map{term(latin(it.text))}else emptyList(),pkg?.let{term(normalize(it))})
        }
        fun search(query:String):List<Entry>{
            val q=normalize(query);if(q.isEmpty())return emptyList()
            val latinQuery=if(extended)latin(q)else ""
            val alternate=if(extended&&q.length>=2)listOf(keyboard(q,ru,en),keyboard(q,en,ru)).filter{it!=q&&it.any(Char::isLetterOrDigit)}.distinct()else emptyList()
            return index.mapNotNull{item->
                var best=Int.MAX_VALUE
                fun accept(rank:Int?){if(rank!=null&&rank<best)best=rank}
                accept(item.name.rank(q))
                for(a in item.aliases)accept(a.rank(q)?.let{if(it==0)1 else it+1})
                if(extended){
                    for(v in alternate){
                        accept(item.name.rank(v)?.plus(10))
                        for(a in item.aliases)accept(a.rank(v)?.plus(10))
                    }
                    if(latinQuery.isNotEmpty())for(a in item.latin)accept(a.rank(latinQuery)?.plus(20))
                }
                if(q.length>=2)accept(item.pkg?.rank(q)?.plus(30))
                if(best==Int.MAX_VALUE)null else Triple(item.entry,best,item.name.text)
            }.sortedWith(compareBy<Triple<Entry,Int,String>>({it.second},{it.third},{it.first.id})).map{it.first}
        }
    }
    fun prepare(entries:List<Entry>,aliases:Map<String,List<String>> = emptyMap(),extended:Boolean=true)=Prepared(entries,aliases,extended)
    fun search(query:String,entries:List<Entry>,aliases:Map<String,List<String>> = emptyMap(),extended:Boolean=true):List<Entry> =
        prepare(entries,aliases,extended).search(query)
}
