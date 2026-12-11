// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class SearchScaleTest{
    @Test fun preservesOriginalRankingAcrossCatalogSizesAndModes(){
        val queries=listOf("app","camera","камера","kamera","rfvthf","tool","memo","notes","org.example","ь","ъ","", "absent")
        for(size in listOf(50,200,500,2000)){
            val entries=(0 until size).map{i->
                val kind=Kind.entries[i%Kind.entries.size]
                val label=listOf("Camera","Камера","App Tool","Notes","camera","Memo","Соль","App")[i%8]
                Entry(if(kind==Kind.APP)"app:org.example.$i" else "fixture:$i",kind,label,Workspace.ROOT,i,i)
            }.shuffled(kotlin.random.Random(42))
            val aliases=entries.filterIndexed{i,_->i%5==0}.associate{it.id to listOf("Memo","Camera Tool","Консоль")}
            for(extended in listOf(false,true)){
                val before=ReferenceSearchMatcher.prepare(entries.filter{it.kind!=Kind.FOLDER},aliases,extended)
                val after=SearchMatcher.prepare(entries,aliases,extended)
                for(q in queries){
                    val expected=before.search(q)
                    assertEquals("size=$size q=$q extended=$extended",expected,after.search(q))
                    for(mode in SearchMode.entries){
                        assertEquals("size=$size q=$q mode=$mode extended=$extended",
                            expected.filter{mode.allows(it.kind)},after.search(q,mode::allows))
                        assertEquals("cached size=$size q=$q mode=$mode extended=$extended",
                            expected.filter{mode.allows(it.kind)},after.searchMode(q,mode))
                        assertEquals(expected.filter{mode.allows(it.kind)},after.searchMode(q,mode))
                    }
                }
            }
        }
    }

    @Test fun rankShortCircuitMatchesReferenceForUnicodeAndOverlappingBands(){
        val labels=listOf("Camera","camera tool","The camera","Камера","Камера Tool",
            "Foo-Bar","foo bar","a/b","a.b","ＡＢＣ","abс","ёж","ь","ъ",
            "🚀 alpha","Straße","e\u0301","é","a_b","...","")
        val entries=labels.mapIndexed{i,label->
            Entry("app:org.camera.$i",Kind.APP,label,Workspace.ROOT,i,i)
        }
        val aliases=entries.mapIndexed{i,e->
            e.id to listOf(labels[(i+3)%labels.size],labels[(i+9)%labels.size],"camera","Камера")
        }.toMap()
        val queries=(labels+listOf("a","am","bar","-","/","_","kamera","rfvthf","org.camera","ё","🚀","z"))
            .flatMap{listOf(it,it.uppercase(java.util.Locale.ROOT)," $it ")}.distinct()
        for(extended in listOf(false,true)){
            val ref=ReferenceSearchMatcher.prepare(entries,aliases,extended)
            val actual=SearchMatcher.prepare(entries,aliases,extended)
            for(q in queries)assertEquals("q=$q extended=$extended",ref.search(q),actual.search(q))
        }
    }

    @Test fun primitiveRanksAndLazyTransliterationPreserveCompatibilityAndMixedScripts(){
        val labels=listOf("ASCII","foo bar","соль","Ь","ъ","ＡＢＣ","K","𝐀","𝑨","ﬃ","Ⅳ","𝔄","Ёж",
            "Café","e\u0301","aБc","🚀 rocket","контакт","a/b","")
        val entries=labels.mapIndexed{i,label->Entry("app:org.fixture.$i",Kind.APP,label,Workspace.ROOT,i,i)}
        val aliases=entries.mapIndexed{i,e->e.id to listOf(labels[(i+1)%labels.size],labels[(i+4)%labels.size],labels[(i+1)%labels.size])}.toMap()
        val queries=(labels+listOf("a","abc","ABC","ffi","iv","sol","сщд","foo","bar","ёж","org.fixture","absent","ь","ъ","🚀","Ａ"))
            .flatMap{listOf(it,it.uppercase(java.util.Locale.ROOT)," $it ")}.distinct()
        for(q in queries){
            assertEquals(ReferenceSearchMatcher.latin(q),SearchMatcher.latin(q))
            assertEquals(ReferenceSearchMatcher.keyboard(q,"abc","абв"),SearchMatcher.keyboard(q,"abc","абв"))
        }
        for(extended in listOf(false,true)){
            val ref=ReferenceSearchMatcher.prepare(entries,aliases,extended)
            val index=SearchMatcher.prepare(entries,aliases,extended)
            for(q in queries+queries.reversed())assertEquals("q=$q extended=$extended",ref.search(q),index.search(q))
        }
    }
    @Test fun deferredTermsKeepResultsIndependentOfQueryOrder(){
        val entries=(0 until 500).map{i->
            Entry("app:org.example.$i",Kind.APP,
                if(i%2==0)"Camera Tool $i" else "Камера инструмент $i",Workspace.ROOT,i,i)
        }
        val aliases=entries.filterIndexed{i,_->i%7==0}.associate{it.id to listOf("Консоль tool","Tool alias")}
        val queries=listOf("camera","tool","камера","kamera","rfvthf","org.example","alias","мент","not-present","c")
        for(extended in listOf(false,true)){
            val reference=ReferenceSearchMatcher.prepare(entries,aliases,extended)
            val actual=SearchMatcher.prepare(entries,aliases,extended)
            for(q in queries+queries.reversed()+queries.shuffled(kotlin.random.Random(7))){
                assertEquals("q=$q extended=$extended",reference.search(q),actual.search(q))
            }
        }
    }

    @Test fun coldAndWarmBroadSearchTiming(){
        for(size in listOf(50,200,500,2000)){
            val entries=(0 until size).map{i->
                Entry("app:bench.$i",Kind.APP,"Common prefix $i",Workspace.ROOT,i,i)
            }
            val begin=System.nanoTime()
            val prepared=SearchMatcher.prepare(entries)
            val preparedAt=System.nanoTime()
            val first=prepared.search("common")
            val firstAt=System.nanoTime()
            val second=prepared.search("common")
            val secondAt=System.nanoTime()
            assertEquals(size,first.size);assertEquals(first,second)
            println("DP_SEARCH_SCALE size=$size scenario=broad_cold_warm build_ms=${(preparedAt-begin)/1_000_000.0} first_ms=${(firstAt-preparedAt)/1_000_000.0} repeat_ms=${(secondAt-firstAt)/1_000_000.0}")
        }
    }

    @Test fun modeCacheColdWarmTimingAtAllCatalogSizes(){
        for(size in listOf(50,200,500,2000)){
            val entries=(0 until size).map{i->
                Entry("app:fixture.$i",Kind.APP,"Common App $i",Workspace.ROOT,i,i)
            }
            val index=SearchMatcher.prepare(entries)
            val begin=System.nanoTime()
            val first=index.searchMode("common",SearchMode.APPS)
            val firstAt=System.nanoTime()
            val samples=ArrayList<Long>()
            repeat(100){
                val start=System.nanoTime()
                val again=index.searchMode("common",SearchMode.APPS)
                samples.add(System.nanoTime()-start)
                assertSame(first,again)
            }
            assertEquals(size,first.size)
            assertEquals(1,index.cachedQueries())
            samples.sort()
            println("DP_SEARCH_SCALE size=$size scenario=mode_cache first_ms=${(firstAt-begin)/1_000_000.0} warm_p95_ms=${samples[94]/1_000_000.0} n=${samples.size}")
        }
    }

    @Test fun repeatedQueryTimingIsReportedWithoutHostDependentThreshold(){
        val queries=listOf("app","camera","tool","org.example","unknown")
        for(size in listOf(50,200,500,2000)){
            val entries=(0 until size).map{i->
                Entry("app:org.example.$i",Kind.APP,"App ${if(i%2==0)"Camera" else "Tool"} $i",Workspace.ROOT,i,i)
            }
            val start=System.nanoTime()
            val index=SearchMatcher.prepare(entries)
            val buildMs=(System.nanoTime()-start)/1_000_000.0
            repeat(10){queries.forEach{index.search(it)}}
            val samples=ArrayList<Long>()
            repeat(20){queries.forEach{q->
                val begin=System.nanoTime()
                val results=index.search(q)
                samples.add(System.nanoTime()-begin)
                assertTrue(results.size<=size)
            }}
            samples.sort()
            val p95=samples[(samples.size*95+99)/100-1]/1_000_000.0
            println("DP_SEARCH_SCALE size=$size build_ms=$buildMs p95_ms=$p95 n=${samples.size}")
        }
    }
}

private object ReferenceSearchMatcher {
    private val ru="йцукенгшщзхъфывапролджэячсмитьбю"
    private val en="qwertyuiop[]asdfghjkl;'zxcvbnm,."
    private val translit=mapOf('а' to "a",'б' to "b",'в' to "v",'г' to "g",'д' to "d",'е' to "e",'ж' to "zh",'з' to "z",'и' to "i",'й' to "y",'к' to "k",'л' to "l",'м' to "m",'н' to "n",'о' to "o",'п' to "p",'р' to "r",'с' to "s",'т' to "t",'у' to "u",'ф' to "f",'х' to "kh",'ц' to "ts",'ч' to "ch",'ш' to "sh",'щ' to "shch",'ъ' to "",'ы' to "y",'ь' to "",'э' to "e",'ю' to "yu",'я' to "ya")
    fun normalize(s:String)=java.text.Normalizer.normalize(s.trim().lowercase(java.util.Locale.ROOT).replace('ё','е'),java.text.Normalizer.Form.NFKC)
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
