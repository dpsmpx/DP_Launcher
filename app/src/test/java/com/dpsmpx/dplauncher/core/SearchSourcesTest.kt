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
    @Test fun dialOnlyOrdinaryNumbers(){
        assertEquals("+79991234567",SearchSources.dialNumber("+7 (999) 123-45-67"))
        for(input in listOf("*100#","12;3","123,45","tel:123","1+23","++123",""))assertNull(SearchSources.dialNumber(input))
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
