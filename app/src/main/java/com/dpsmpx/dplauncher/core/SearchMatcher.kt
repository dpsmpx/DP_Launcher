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
    private fun rank(q:String,s:String):Int?=when{
        s==q->0
        s.startsWith(q)->2
        s.split(words).any{it.startsWith(q)}->3
        q in s->4
        else->null
    }
    fun search(query:String,entries:List<Entry>,aliases:Map<String,List<String>> = emptyMap(),extended:Boolean=true):List<Entry>{
        val q=normalize(query);if(q.isEmpty())return emptyList()
        val latinQuery=if(extended)latin(q)else ""
        // Single-character queries remain literal rather than matching accidental keyboard substitutions.
        val alternate=if(extended&&q.length>=2) listOf(keyboard(q,ru,en),keyboard(q,en,ru)).filter{it!=q&&it.any(Char::isLetterOrDigit)}.distinct() else emptyList()
        return entries.mapNotNull{e->
            val name=normalize(e.label)
            val a=aliases[e.id].orEmpty().map(::normalize)
            val direct=listOfNotNull(rank(q,name),a.mapNotNull{rank(q,it)?.let{n->if(n==0)1 else n+1}}.minOrNull()).minOrNull()
            val extra=if(extended) (alternate.flatMap{v->(listOf(name)+a).mapNotNull{rank(v,it)?.plus(10)}}+
                (listOf(name)+a).mapNotNull{if(latinQuery.isNotEmpty())rank(latinQuery,latin(it))?.plus(20) else null}).minOrNull() else null
            val pkg=when{
                e.kind!=Kind.APP->null
                e.id.startsWith(ProfileIdentity.PERSONAL)->e.id.removePrefix(ProfileIdentity.PERSONAL)
                ProfileIdentity.secondary(e.id)->e.id.substringAfterLast(':')
                else->null
            }
            // Package matches rank below labels/aliases and do not use transliteration.
            val packageScore=if(q.length>=2&&pkg!=null)rank(q,normalize(pkg))?.plus(30) else null
            val score=listOfNotNull(direct,extra,packageScore).minOrNull()
            score?.let{Triple(e,it,name)}
        }.sortedWith(compareBy<Triple<Entry,Int,String>>({it.second},{it.third},{it.first.id})).map{it.first}
    }
}
