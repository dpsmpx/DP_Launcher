// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.*
import org.junit.Test

class CompactCategoryIndexTest{
    private fun fixture(keys:List<String>,size:Int=64):ByteArray{
        val b=ByteBuffer.allocate(keys.sumOf{19+it.length}).order(ByteOrder.LITTLE_ENDIAN)
        keys.forEachIndexed{i,key->
            val rows=if(i==keys.lastIndex)3 else size
            b.put(key.length.toByte()).put(key.toByteArray(Charsets.US_ASCII))
                .putLong(32L+i*16).putInt(16).putInt(rows*5).putShort(rows.toShort())
        }
        return b.array()
    }
    private fun parse(bytes:ByteArray,count:Int=3,size:Int=64)=
        CompactCategoryIndex.parse(bytes,count,size,32,32L+count*16)
    @Test fun exactCaseAndPredecessor(){
        val keys=listOf("org.A","org.a","org.b")
        val bytes=fixture(keys)
        val index=parse(bytes)
        assertEquals(131L,index.packageCount)
        assertEquals(3,index.size)
        assertEquals(bytes.size+12,index.payloadBytes())
        for((key,block) in listOf("!" to -1,"org.A" to 0,"org.A.x" to 0,"org.Z" to 0,"org.a" to 1,"org.a.x" to 1,"org.b" to 2,"zzz" to 2))
            assertEquals(key,block,index.blockFor(key))
        assertEquals(64L,index.offset(2));assertEquals(16,index.packed(2))
        assertEquals(15,index.raw(2));assertEquals(3,index.rows(2))
    }
    @Test fun validatesEveryEntryAndRejectsTrailingData(){
        val keys=listOf("a","b","c")
        val bytes=fixture(keys)
        val mutations=listOf(bytes.copyOf(bytes.size-1),bytes+byteArrayOf(0),
            bytes.clone().also{it[0]=0},bytes.clone().also{it[1]=0},
            bytes.clone().also{it[21]=97},
            bytes.clone().also{ByteBuffer.wrap(it).order(ByteOrder.LITTLE_ENDIAN).putLong(2,33)},
            bytes.clone().also{ByteBuffer.wrap(it).order(ByteOrder.LITTLE_ENDIAN).putInt(10,0)},
            bytes.clone().also{ByteBuffer.wrap(it).order(ByteOrder.LITTLE_ENDIAN).putShort(18,3.toShort())})
        for(bad in mutations)assertThrows(IOException::class.java){parse(bad)}
        assertThrows(IOException::class.java){parse(bytes,3,32)}
        assertThrows(IOException::class.java){CompactCategoryIndex.parse(bytes,3,64,32,81)}
    }
    @Test fun unsignedLengthsAndMaximumIndexKey(){
        val keys=listOf("a".repeat(255),"b".repeat(255))
        val index=parse(fixture(keys),2)
        assertEquals(0,index.blockFor(keys[0]))
        assertEquals(1,index.blockFor(keys[1]))
        assertEquals(0,index.compareKey(keys[0].toByteArray(),0,255,0))
        assertTrue(index.compareKey("a".toByteArray(),0,1,0)<0)
    }
    @Test fun validatesDecodedBoundaryWithoutMaterializingStrings(){
        val index=parse(fixture(listOf("a","b","c")))
        val raw=byteArrayOf(0,1,1,1,97,0,1,2,1,98)
        assertThrows(IOException::class.java){CompactCategoryBlock.decodeIndexed(raw,raw.size,2,index,0)}
        val valid=byteArrayOf(0,1,1,1,97,1,1,2,1,97)
        val block=CompactCategoryBlock.decodeIndexed(valid,valid.size,2,index,0)
        assertEquals(CompactCategoryReader.Value(2,1),block.find("aa"))
        assertThrows(IOException::class.java){CompactCategoryBlock.decodeIndexed(valid,valid.size,2,index,1)}
    }
}
