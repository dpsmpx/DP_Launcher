// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.util.Base64
import org.junit.Assert.*
import org.junit.Test

class CompactCategoryReaderTest{
    // Independent Python struct/zlib fixture: 131 rows, two blocks, case-sensitive keys.
    private val fixture=Base64.getDecoder().decode(
        "RFBDQVQwMDGAAAAAAgAAAOAAAAAAAAAAKAEAAAAAAAB4nJXRTQrCMBBAYdOKEBBsLlLyn3TtSYqELlQsuvH45h3AxazCx2TCgxwmpV/vbW7f9bk/2nxdP+18HPSN86T0ft+stUYN2hk1am+U0gFGmGCGBVa4TEO/bLHDnnGAESaYYYEV9pX+tMUOe8YBRphghgVW2Fd6iDwsysOSPCzLw4o8rMrDFlnYZeQr5WVOXub/l/0Axzw0MnicYxBi5MwvStdLrUjMLchJ1SvITjc0MhNkZOI0F2Rk5rQAAIgIBzIQb3JnLmV4YW1wbGUuQ2FzZSAAAAAAAAAAmAAAAKQCAACAABJvcmcuZXhhbXBsZS5wa2cxMja4AAAAAAAAACgAAAAgAAAAAwB7InNjaGVtYSI6W10sInRhYmxlcyI6e30sInVzZXJfdmVyc2lvbiI6MX0=")
    private fun withFile(bytes:ByteArray=fixture,block:(File)->Unit){
        val file=Files.createTempFile("compact-category-",".bin").toFile()
        try{file.writeBytes(bytes);block(file)}finally{file.delete()}
    }
    private fun value(category:Int)=CompactCategoryReader.Value(category,9)
    private fun key(i:Int)="org.example.pkg"+i.toString().padStart(3,'0')
    @Test fun caseSensitiveLookupAndBlockBoundaries()=withFile{file->
        CompactCategoryReader.open(file).use{reader->
            assertEquals(128,reader.blockSize)
            assertEquals(2,reader.blockCount)
            assertEquals(131L,reader.packageCount)
            assertEquals(value(1),reader.find("org.example.Case"))
            assertEquals(value(2),reader.find("org.example.case"))
            for(i in 0..128)assertEquals(key(i),value(i%3+1),reader.find(key(i)))
            for(miss in listOf("org.example.CASE",key(129),"!missing","zzz","é","", "x".repeat(256)))
                assertNull(miss,reader.find(miss))
        }
    }
    @Test fun traversalAndMetadata()=withFile{file->
        CompactCategoryReader.open(file).use{reader->
            val rows=ArrayList<CompactCategoryReader.Row>()
            assertEquals(131L,reader.visitRows{rows.add(it)})
            assertEquals("org.example.Case",rows.first().key)
            assertEquals(key(128),rows.last().key)
            assertEquals(0,reader.retainedBlocks())
            assertEquals("""{"schema":[],"tables":{},"user_version":1}""",reader.metadata())
        }
    }
    @Test fun boundedBatchDeduplicatesAndCacheEvicts()=withFile{file->
        CompactCategoryReader.open(file,1).use{reader->
            val keys=listOf(key(128),key(0),key(126),key(128),"missing")
            assertEquals(mapOf(key(128) to value(3),key(0) to value(1),key(126) to value(1)),reader.findAll(keys))
            assertEquals(1,reader.retainedBlocks())
            reader.clearCache()
            assertEquals(0,reader.retainedBlocks())
            assertThrows(IllegalArgumentException::class.java){reader.findAll(List(129){key(0)})}
        }
        CompactCategoryReader.open(file,0).use{reader->
            assertEquals(value(1),reader.find(key(0)))
            assertEquals(0,reader.retainedBlocks())
        }
    }
    @Test fun batchSortPreservesBlockOrderAndDecodesOnceWithoutCache()=withFile{file->
        CompactCategoryReader.open(file,0).use{reader->
            val keys=listOf(key(128),key(3),key(0),key(128),key(2),key(127),key(3),"missing","é")
            val before=reader.decodedBlocks()
            val result=reader.findAll(keys)
            assertEquals(listOf(key(3),key(0),key(2),key(128),key(127)),result.keys.toList())
            assertEquals(2L,reader.decodedBlocks()-before)
            assertEquals(0,reader.retainedBlocks())
            assertEquals(keys.mapNotNull{k->reader.find(k)?.let{k to it}}.toMap(),result)
        }
    }
    @Test fun emptyInvalidAndBeforeFirstKeysDoNotDecode()=withFile{file->
        CompactCategoryReader.open(file).use{reader->
            assertTrue(reader.findAll(emptyList()).isEmpty())
            assertTrue(reader.findAll(listOf("","é","!","x".repeat(256),"\u0000")).isEmpty())
            assertEquals(0L,reader.decodedBlocks())
        }
    }
    @Test fun maximumDuplicateBatchReusesDecodedBlock()=withFile{file->
        CompactCategoryReader.open(file,1).use{reader->
            val batch=List(128){key(128)}
            repeat(3){assertEquals(mapOf(key(128) to value(3)),reader.findAll(batch))}
            assertEquals(1L,reader.decodedBlocks())
            reader.clearCache()
            assertEquals(mapOf(key(128) to value(3)),reader.findAll(batch))
            assertEquals(2L,reader.decodedBlocks())
        }
    }
    @Test fun checkpointsCannotChangeSnapshottedKeys()=withFile{file->
        CompactCategoryReader.open(file).use{reader->
            val input=mutableListOf(key(128),key(0))
            var calls=0
            val actual=reader.findAll(input){if(++calls==1)input.clear()}
            assertEquals(mapOf(key(0) to value(1),key(128) to value(3)),actual)
            assertTrue(input.isEmpty())
        }
    }
    @Test fun cachedArenaSurvivesScratchReuseAndFullTraversal()=withFile{file->
        CompactCategoryReader.open(file,2).use{reader->
            assertEquals(value(1),reader.find(key(0)))
            val first=reader.retainedPayloadBytes()
            assertTrue(first>0)
            assertEquals(value(3),reader.find(key(128)))
            val both=reader.retainedPayloadBytes()
            assertTrue(both>first)
            assertEquals(131L,reader.visitRows{})
            assertEquals(both,reader.retainedPayloadBytes())
            assertEquals(value(1),reader.find(key(0)))
            assertEquals(value(3),reader.find(key(128)))
            reader.clearCache()
            assertEquals(0,reader.retainedPayloadBytes())
        }
    }
    @Test fun cancellationDoesNotReturnPartialResults()=withFile{file->
        CompactCategoryReader.open(file).use{reader->
            var calls=0
            assertThrows(InterruptedException::class.java){
                reader.findAll(listOf(key(0),key(128))){if(++calls==3)throw InterruptedException()}
            }
            assertEquals(value(3),reader.find(key(128)))
        }
    }
    @Test fun malformedHeadersAndIndexRejected(){
        val variants=listOf(fixture.copyOf(20),fixture.clone().also{it[0]=0},
            fixture.clone().also{ByteBuffer.wrap(it).order(ByteOrder.LITTLE_ENDIAN).putInt(12,100001)},
            fixture.clone().also{ByteBuffer.wrap(it).order(ByteOrder.LITTLE_ENDIAN).putLong(16,Long.MAX_VALUE)},
            fixture.clone().also{it[224]=0})
        for(bytes in variants)withFile(bytes){file->assertThrows(IOException::class.java){CompactCategoryReader.open(file).close()}}
    }
    @Test fun corruptCompressedBlockIsNeverCached(){
        val bytes=fixture.clone().also{it[32]=0}
        withFile(bytes){file->
            CompactCategoryReader.open(file).use{reader->
                repeat(2){assertThrows(IOException::class.java){reader.find(key(0))}}
                assertEquals(0,reader.retainedBlocks())
                assertEquals(value(3),reader.find(key(128)))
            }
        }
    }
    @Test fun closeIsIdempotentAndRejectsReads()=withFile{file->
        val reader=CompactCategoryReader.open(file)
        reader.close();reader.close()
        assertThrows(IllegalStateException::class.java){reader.find(key(0))}
        assertThrows(IllegalStateException::class.java){reader.metadata()}
    }
    @Test fun pythonWriterFixtureInCi(){
        val dir=System.getenv("DP_COMPACT_READER_FIXTURE") ?: return
        for(size in listOf(64,128,512)){
            val file=File(dir,"fixture-$size.bin")
            assertTrue(file.isFile)
            CompactCategoryReader.open(file).use{reader->
                assertEquals(size,reader.blockSize)
                assertEquals(1104L,reader.packageCount)
                assertEquals((1104+size-1)/size,reader.blockCount)
                assertEquals(1104L,reader.visitRows{row->
                    assertTrue(row.value.categoryId in 1..2)
                    assertEquals(9,row.value.sourceId)
                })
                val tools=reader.find("org.fdroid.fdroid")!!
                val games=reader.find("org.example.Case")!!
                assertNotEquals(tools,games)
                assertEquals(tools,reader.find("org.example.case"))
                assertEquals(tools,reader.find("org.example.package1099"))
                val packageKeys=(0..1099).map{"org.example.package"+it.toString().padStart(4,'0')}
                for(batch in packageKeys.chunked(128))assertEquals(batch.associateWith{tools},reader.findAll(batch))
                assertTrue(reader.retainedBlocks()<=4)
                assertNull(reader.find("org.example.CASE"))
                assertTrue(reader.metadata().contains("fine_classes"))
            }
        }
    }
}
