// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import java.io.ByteArrayOutputStream
import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

class CompactCategoryBlockTest{
    private fun encode(keys:List<String>):ByteArray{
        val out=ByteArrayOutputStream()
        var previous=""
        for((i,key) in keys.withIndex()){
            val prefix=previous.commonPrefixWith(key).length
            val suffix=key.substring(prefix).toByteArray(Charsets.US_ASCII)
            out.write(prefix);out.write(suffix.size);out.write(if(i%2==0)255 else 1);out.write(255)
            out.write(suffix);previous=key
        }
        return out.toByteArray()
    }
    private fun decode(raw:ByteArray,keys:List<String>,next:String?=null)=
        CompactCategoryBlock.decode(raw,raw.size,keys.size,keys.first(),next)
    @Test fun casePrefixAndUnsignedIds(){
        val keys=listOf("a.A","a.a","a.a.b","a.b","z")
        val raw=encode(keys)
        val block=decode(raw,keys,"zz")
        keys.forEachIndexed{i,key->
            val value=CompactCategoryReader.Value(if(i%2==0)255 else 1,255)
            assertEquals(value,block.find(key))
            assertEquals(CompactCategoryReader.Row(key,value),block.row(i))
        }
        for(miss in listOf("a","a.A.a","a.a.a","a.c","zz","A"))assertNull(block.find(miss))
        assertEquals(keys.sumOf{it.length}+(keys.size+1)*4+keys.size*2,block.payloadBytes())
    }
    @Test fun maximumLengthAndArenaGrowth(){
        val keys=List(512){"a".repeat(252)+it.toString().padStart(3,'0')}
        val raw=encode(keys)
        val block=decode(raw,keys)
        assertEquals(512,block.size)
        assertEquals(keys.last(),block.row(511).key)
        assertEquals(CompactCategoryReader.Value(255,255),block.find(keys[510]))
        assertEquals(512*255+513*4+512*2,block.payloadBytes())
        raw.fill(0)
        assertEquals(keys.first(),block.row(0).key)
    }
    @Test fun invalidPrefixOrderAsciiAndBoundary(){
        val keys=listOf("a.a","a.b")
        val raw=encode(keys)
        val bad=listOf(raw.clone().also{it[0]=1},raw.clone().also{it[4]=(-1).toByte()},
            raw.clone().also{it[2]=0},raw.clone().also{it[it.lastIndex]='A'.code.toByte()},
            raw+byteArrayOf(1))
        for(bytes in bad)assertThrows(IOException::class.java){decode(bytes,keys)}
        assertThrows(IOException::class.java){CompactCategoryBlock.decode(raw,raw.size,2,"a.A",null)}
        assertThrows(IOException::class.java){decode(raw,keys,"a.b")}
    }
    @Test fun nonMaximalPrefixStillPreservesOrder(){
        val raw=byteArrayOf(0,3,1,1,97,46,97,0,3,2,1,97,46,98)
        val block=decode(raw,listOf("a.a","a.b"))
        assertEquals(CompactCategoryReader.Value(2,1),block.find("a.b"))
    }
}
