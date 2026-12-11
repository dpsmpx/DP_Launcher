// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class DistinctCatalogBatchesTest{
    @Test fun emptyStillChecksCancellation(){
        var checks=0
        assertEquals(0,DistinctCatalogBatches.visit(emptyList(),{checks++}){fail("Unexpected batch")})
        assertTrue(checks>=1)
    }
    @Test fun firstSeenOrderAndBoundedBatches(){
        val names=(0 until 260).map{"p"+it}
        val batches=mutableListOf<List<String>>()
        assertEquals(260,DistinctCatalogBatches.visit(names+names.reversed()){batches.add(it.toList())})
        assertEquals(listOf(128,128,4),batches.map{it.size})
        assertEquals(names,batches.flatten())
    }
    @Test fun exactCaseAndDuplicates(){
        val batches=mutableListOf<String>()
        assertEquals(2,DistinctCatalogBatches.visit(listOf("a","A","a")){batches.addAll(it)})
        assertEquals(listOf("a","A"),batches)
    }
    @Test fun obsoleteBeforeFirstBatchNeverCallsConsumer(){
        val epoch=CatalogScanEpoch()
        val token=epoch.capture()
        epoch.invalidate()
        try{
            DistinctCatalogBatches.visit(listOf("a"),{epoch.requireCurrent(token)}){fail("Unexpected query")}
            fail("Expected supersession")
        }catch(_:CatalogScanEpoch.Superseded){}
    }
    @Test fun obsoleteAfterFirstBatchNeverQueriesNextBatch(){
        val epoch=CatalogScanEpoch()
        val token=epoch.capture()
        var batches=0
        try{
            DistinctCatalogBatches.visit((0 until 300).map{it.toString()},{epoch.requireCurrent(token)}){
                batches++
                epoch.invalidate()
            }
            fail("Expected supersession")
        }catch(_:CatalogScanEpoch.Superseded){}
        assertEquals(1,batches)
    }
    @Test fun checksLongDuplicateInputWithoutMoreQueries(){
        var reads=0
        val names=Iterable{object:Iterator<String>{
            override fun hasNext()=reads<1000
            override fun next():String{reads++;return "same"}
        }}
        try{
            DistinctCatalogBatches.visit(names,{if(reads>=256)throw CatalogScanEpoch.Superseded()}){
                fail("Duplicate input should be cancelled before final flush")
            }
            fail("Expected supersession")
        }catch(_:CatalogScanEpoch.Superseded){}
        assertEquals(256,reads)
    }
}
