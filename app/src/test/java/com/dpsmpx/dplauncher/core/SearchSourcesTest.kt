// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class SearchSourcesTest{
    @Test fun matchesNamesAndNumbers(){
        val hit=PhoneHit("Иван Петров","+7 (999) 123-45-67")
        assertEquals(0,SearchSources.rank(hit,"Иван Петров"))
        assertEquals(1,SearchSources.rank(hit,"иван"))
        assertEquals(3,SearchSources.rank(hit,"ivan"))
        assertEquals(4,SearchSources.rank(hit,"999123"))
        assertEquals(0,SearchSources.rank(hit,"79991234567"))
        assertEquals(2,SearchSources.rank(hit,"петр ива"))
        assertEquals(3,SearchSources.rank(hit,"petr iva"))
        assertNull(SearchSources.rank(hit,"123abc"))
        assertNull(SearchSources.rank(hit,""))
        assertNull(SearchSources.rank(hit,"ь"))
    }
    @Test fun boundedTopResultsMatchFullReferenceForLargeBook(){
        val input=(0 until 20_000).map{i->
            val name=if(i%3==0)"Иван" else if(i%3==1)"Иван Петров "+i else "Петров Иван "+i
            PhoneHit(name,"+1202555"+(i%10000).toString().padStart(4,'0'))
        } + listOf(PhoneHit("Иван","+1 202 555 0000"),PhoneHit("Иван","+12025550000"))
        val prepared=SearchSources.prepare("иван")
        val expected=input.mapNotNull{hit->
            val rank=prepared.rank(hit) ?: return@mapNotNull null
            val number=SearchSources.dialNumber(hit.number) ?: return@mapNotNull null
            Triple(rank,hit,number)
        }.sortedWith(compareBy<Triple<Int,PhoneHit,String>>({it.first},{it.second.name},{it.second.number}))
            .distinctBy{it.second.name to it.third}.take(30).map{it.second}
        val top=SearchSources.TopContacts("иван")
        for(hit in input.asReversed())top.offer(hit)
        assertEquals(30,top.results().size)
        assertEquals(expected,top.results())
    }
    @Test fun contactOverflowCountsOnlyEligibleDistinctKeys(){
        val top=SearchSources.TopContacts("demo",2){it.name=="Demo hidden"}
        top.offer(PhoneHit("Demo B","+1 202 555 0107"))
        top.offer(PhoneHit("Demo B","+12025550107"))
        top.offer(PhoneHit("Demo C","1234"))
        top.offer(PhoneHit("Demo hidden","5678"))
        top.offer(PhoneHit("Demo invalid","*100#"))
        top.offer(PhoneHit("Unrelated","9999"))
        assertFalse(top.moreMatches)
        top.offer(PhoneHit("Demo Z","5678"))
        assertTrue(top.moreMatches)
        assertEquals(listOf("Demo B","Demo C"),top.results().map{it.name})
        top.offer(PhoneHit("Demo A","9999"))
        assertEquals(listOf("Demo A","Demo B"),top.results().map{it.name})
        assertTrue(top.moreMatches)
    }
    @Test fun expandedContactResultsAreStablePrefixesAndBounded(){
        val input=(0 until 105).map{PhoneHit("Demo "+it.toString().padStart(3,'0'),"12345"+it)}
        fun top(limit:Int)=SearchSources.TopContacts("demo",limit).apply{input.asReversed().forEach(::offer)}
        for(limit in listOf(30,60,90,100)){
            val matches=top(limit)
            assertTrue(matches.moreMatches)
            assertEquals(input.take(limit),matches.results())
        }
        assertEquals(60,ContactResultLimits.next(30))
        assertEquals(90,ContactResultLimits.next(60))
        assertEquals(100,ContactResultLimits.next(90))
        assertNull(ContactResultLimits.next(100))
        assertNull(ContactResultLimits.next(0))
    }
    @Test fun exactPhoneIsPrioritizedAndDuplicateFormattingIsDeterministic(){
        val top=SearchSources.TopContacts("2025550107",2)
        top.offer(PhoneHit("B","+12025550107"))
        top.offer(PhoneHit("A","2025550107"))
        top.offer(PhoneHit("B","+1 202 555 0107"))
        top.offer(PhoneHit("C","+12025550107"))
        assertEquals(listOf(PhoneHit("A","2025550107"),PhoneHit("B","+1 202 555 0107")),top.results())
    }
    @Test fun dialOnlyOrdinaryNumbers(){
        assertEquals("+79991234567",SearchSources.dialNumber("+7 (999) 123-45-67"))
        for(input in listOf("*100#","12;3","123,45","tel:123","1+23","++123",""))assertNull(SearchSources.dialNumber(input))
    }
    @Test fun providerSelectionAndEncoding(){
        val endpoints=mapOf(WebSearchEngine.GOOGLE to "https://www.google.com/search?q=",
            WebSearchEngine.YANDEX to "https://yandex.ru/search/?text=",
            WebSearchEngine.BING to "https://www.bing.com/search?q=",
            WebSearchEngine.DUCKDUCKGO to "https://duckduckgo.com/?q=",
            WebSearchEngine.BRAVE to "https://search.brave.com/search?q=")
        for((engine,prefix) in endpoints){
            assertEquals(engine,WebSearchEngine.fromStored(engine.name))
            assertEquals(prefix+"%D1%8F+%26%23%2B",SearchSources.web("я &#+",engine))
            assertNull(SearchSources.web(" ",engine))
            assertNull(SearchSources.web("a\nb",engine))
            assertNull(SearchSources.web("x".repeat(2049),engine))
        }
        assertEquals(WebSearchEngine.GOOGLE,WebSearchEngine.fromStored(null))
        assertEquals(WebSearchEngine.GOOGLE,WebSearchEngine.fromStored("https://example.com"))
        assertEquals("https://example.com/",SearchSources.direct("https://example.com"))
    }
    @Test fun googleEscapesQueryAndDirectLinksRequireHost(){
        assertEquals("https://www.google.com/search?q=a+%26+b%23c",SearchSources.google("a & b#c"))
        assertNull(SearchSources.google(" "))
        assertNull(SearchSources.direct("telegram"))
        assertNull(SearchSources.direct("javascript://example.com"))
        assertEquals("https://example.com/path",SearchSources.direct("example.com/path"))
        assertEquals("https://example.com/",SearchSources.direct("https://example.com"))
    }
}
