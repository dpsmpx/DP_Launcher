// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class BoundedSearchRankingTest{
    @Test fun alphabeticalMatchesStableFullSortWithUnicodeAndDuplicateLabels(){
        for(size in listOf(50,200,500,2000)){
            val entries=(0 until size).map{i->
                Entry("app:$i",if(i%7==0)Kind.FOLDER else Kind.APP,
                    listOf("Ёлка","елка","Camera","ＣＡＭＥＲＡ","a","A","Камера","🚀")[i%8],Workspace.ROOT,i,i)
            }.shuffled(kotlin.random.Random(42))
            for(limit in listOf(-1,0,1,30,size+1)){
                val expected=entries.filter{it.kind!=Kind.FOLDER}.sortedBy{SearchMatcher.normalize(it.label)}.take(limit.coerceAtLeast(0))
                assertEquals(expected,EmptySearchRanking.alphabetical(entries.asSequence(),limit))
            }
        }
    }
    @Test fun usageTopMatchesValidFullRankingAndStableDuplicates(){
        for(size in listOf(50,200,500,2000)){
            val entries=(0 until size).map{i->
                Entry("app:${i%97}",if(i%11==0)Kind.FOLDER else Kind.APP,"Label $i",Workspace.ROOT,i,i)
            }.shuffled(kotlin.random.Random(7))
            val stats=(0 until 97).filter{it%9!=0}.associate{"app:$it" to LaunchStat((it%6-1).toLong(),(it%5-1).toLong())}
            for(frequent in listOf(false,true))for(limit in listOf(-1,0,1,30,size+1)){
                val order=if(frequent)compareByDescending<Entry>{stats[it.id]?.count?:0}.thenByDescending{stats[it.id]?.last?:0}
                    else compareByDescending<Entry>{stats[it.id]?.last?:0}.thenByDescending{stats[it.id]?.count?:0}
                val expected=entries.filter{it.kind!=Kind.FOLDER&&(stats[it.id]?.count?:0)>0&&(stats[it.id]?.last?:0)>0}.sortedWith(order.thenBy{it.id}).take(limit.coerceAtLeast(0))
                assertEquals(expected,UsageRanking.rank(entries,stats,frequent,limit))
                assertEquals(expected,UsageRanking.rank(entries.asSequence(),stats,frequent,limit))
            }
        }
    }
    @Test fun usageRankingRejectsInvalidRowsAndKeepsStableValidTies(){
        val entries=listOf("zeroTime","negativeTime","zeroCount","negativeCount","missing","valid","valid").mapIndexed{i,id->
            Entry(id,Kind.APP,"Label $i",Workspace.ROOT,i,i)
        }
        val stats=mapOf("zeroTime" to LaunchStat(10,0),"negativeTime" to LaunchStat(10,-1),
            "zeroCount" to LaunchStat(0,100),"negativeCount" to LaunchStat(-1,100),
            "valid" to LaunchStat(1,1))
        for(frequent in listOf(false,true)){
            assertEquals(entries.takeLast(2),UsageRanking.rank(entries,stats,frequent,10))
            assertEquals(entries.takeLast(2).take(1),UsageRanking.rank(entries.asSequence(),stats,frequent,1))
            assertTrue(UsageRanking.rank(sequence<Entry>{error("must not consume")},stats,frequent,0).isEmpty())
        }
    }
    @Test fun zeroLimitDoesNotConsumeInputAndPositiveLimitDoesNotTruncateIncorrectly(){
        val unused=sequence<Int>{error("must not consume")}
        assertTrue(BoundedSearchRanking.first(unused,0,naturalOrder()).isEmpty())
        assertEquals(listOf(1,2,3),BoundedSearchRanking.first(sequenceOf(8,3,7,2,1,6),3,naturalOrder()))
        assertEquals(listOf(1,2),BoundedSearchRanking.first(sequenceOf(2,1),Int.MAX_VALUE,naturalOrder()))
    }
    @Test fun exclusionsOnlyComputeKeysForPresentNamespacesAndFreezeInput(){
        val keys=mutableSetOf("app:app:a","contact:hash")
        val snapshot=SearchExclusions(keys)
        keys.clear()
        assertTrue(snapshot.hasNamespace("app:"))
        assertTrue(snapshot.hasNamespace("contact:"))
        assertFalse(snapshot.hasNamespace("web:"))
        assertFalse(snapshot.contains("web:"){error("unneeded hash")})
        assertFalse(snapshot.contains("history:"){error("unneeded hash")})
        assertTrue(snapshot.contains("app:"){"app:app:a"})
        assertFalse(snapshot.contains("app:"){"app:app:b"})
        assertTrue(snapshot.contains("contact:"){"contact:hash"})
        assertFalse(SearchExclusions(emptySet()).contains("contact:"){error("unneeded hash")})
    }
}
