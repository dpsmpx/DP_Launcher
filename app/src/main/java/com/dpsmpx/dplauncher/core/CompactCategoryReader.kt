// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.Inflater

/** Experimental DPCAT001 reader. Caller must verify the trusted asset digest
 * before opening; this class validates structure, not authenticity.
 * All reads are serialized. No whole-dictionary decompression or Android dependencies.
 */
internal class CompactCategoryReader private constructor(
    private val file:RandomAccessFile,private val cacheBlocks:Int
):Closeable{
    data class Value(val categoryId:Int,val sourceId:Int)
    internal data class Row(val key:String,val value:Value)
    private data class Block(val offset:Long,val packed:Int,val raw:Int,val rows:Int)
    private val keys=ArrayList<String>()
    private val blocks=ArrayList<Block>()
    private val cache=object:LinkedHashMap<Int,List<Row>>(8,0.75f,true){
        override fun removeEldestEntry(eldest:MutableMap.MutableEntry<Int,List<Row>>?)=size>cacheBlocks
    }
    private var metadataOffset=0L
    private var metadataLength=0
    private var closed=false
    var blockSize=0
        private set
    var packageCount=0L
        private set
    internal val blockCount:Int get()=blocks.size

    private fun valid(condition:Boolean,message:String){
        if(!condition)throw IOException(message)
    }
    private fun readBytes(count:Int):ByteArray=ByteArray(count).also{file.readFully(it)}
    private fun ascii(bytes:ByteArray):String{
        valid(bytes.isNotEmpty()&&bytes.all{it.toInt() in 1..127},"Invalid ASCII key")
        return String(bytes,Charsets.US_ASCII)
    }
    private fun initIndex(){
        val length=file.length()
        valid(length>=HEADER,"Truncated header")
        val header=ByteBuffer.wrap(readBytes(HEADER)).order(ByteOrder.LITTLE_ENDIAN)
        val magic=ByteArray(8).also{header.get(it)}
        valid(magic.contentEquals("DPCAT001".toByteArray(Charsets.US_ASCII)),"Invalid catalog magic")
        blockSize=header.int
        val count=header.int
        val indexOffset=header.long
        metadataOffset=header.long
        valid(blockSize==128||blockSize==512,"Unsupported block size")
        valid(count in 1..MAX_BLOCKS,"Invalid block count")
        valid(indexOffset>HEADER&&metadataOffset>indexOffset&&metadataOffset<length&&
            length-metadataOffset<=MAX_METADATA,"Invalid section boundaries")
        val indexLength=metadataOffset-indexOffset
        valid(indexLength in count*20L..count*274L,"Invalid index length")
        metadataLength=(length-metadataOffset).toInt()
        file.seek(indexOffset)
        val index=ByteBuffer.wrap(readBytes(indexLength.toInt())).order(ByteOrder.LITTLE_ENDIAN)
        var next=HEADER.toLong()
        repeat(count){i->
            VerifiedCategoryCopy.checkCancelled()
            valid(index.remaining()>=1,"Truncated index")
            val keyLength=index.get().toInt() and 255
            valid(keyLength>0&&index.remaining()>=keyLength+18,"Truncated index entry")
            val key=ascii(ByteArray(keyLength).also{index.get(it)})
            val offset=index.long
            val packed=index.int
            val raw=index.int
            val rows=index.short.toInt() and 65535
            valid((keys.isEmpty()||key>keys.last())&&offset==next&&rows in 1..blockSize&&
                (i==count-1||rows==blockSize)&&raw in rows*5..rows*259&&packed in 1..raw+1024&&
                offset<=indexOffset-packed,"Invalid index entry")
            keys.add(key);blocks.add(Block(offset,packed,raw,rows))
            next=offset+packed
            packageCount+=rows
        }
        valid(!index.hasRemaining()&&next==indexOffset,"Invalid index boundaries")
    }
    private fun ensureOpen(){check(!closed){"Catalog reader is closed"}}
    private fun keyAllowed(key:String)=key.length in 1..255&&key.all{it.code in 1..127}
    private fun blockFor(key:String):Int{
        val index=keys.binarySearch(key)
        return if(index>=0)index else -index-2
    }
    private fun decode(index:Int):List<Row>{
        VerifiedCategoryCopy.checkCancelled()
        val block=blocks[index]
        file.seek(block.offset)
        val packed=readBytes(block.packed)
        val raw=ByteArray(block.raw+1)
        val inflater=Inflater()
        try{
            inflater.setInput(packed)
            var size=0
            while(!inflater.finished()){
                VerifiedCategoryCopy.checkCancelled()
                valid(size<raw.size,"Inflated block exceeds declared length")
                val n=inflater.inflate(raw,size,raw.size-size)
                valid(n>0||inflater.finished(),"Incomplete or dictionary-dependent zlib block")
                size+=n
            }
            valid(size==block.raw&&inflater.remaining==0,"Invalid compressed block length")
        }catch(e:java.util.zip.DataFormatException){throw IOException("Invalid compressed block",e)}
        finally{inflater.end()}
        val rows=ArrayList<Row>(block.rows)
        var pos=0
        var previous=""
        repeat(block.rows){
            valid(pos+4<=block.raw,"Truncated app row")
            val prefix=raw[pos++].toInt() and 255
            val suffix=raw[pos++].toInt() and 255
            val category=raw[pos++].toInt() and 255
            val source=raw[pos++].toInt() and 255
            valid(prefix<=previous.length&&suffix>0&&prefix+suffix<=255&&pos+suffix<=block.raw&&
                category>0&&source>0,"Invalid app row")
            val key=previous.substring(0,prefix)+ascii(raw.copyOfRange(pos,pos+suffix))
            pos+=suffix
            valid(key>previous,"Invalid row order")
            rows.add(Row(key,Value(category,source)))
            previous=key
        }
        valid(pos==block.raw&&rows.first().key==keys[index]&&
            (index==keys.lastIndex||previous<keys[index+1]),"Invalid block boundary")
        return rows
    }
    private fun cached(index:Int):List<Row>{
        cache[index]?.let{return it}
        return decode(index).also{if(cacheBlocks>0)cache[index]=it}
    }
    private fun lookup(rows:List<Row>,key:String):Value?{
        val i=rows.binarySearchBy(key){it.key}
        return if(i>=0)rows[i].value else null
    }
    @Synchronized fun find(key:String):Value?{
        ensureOpen();VerifiedCategoryCopy.checkCancelled()
        if(!keyAllowed(key))return null
        val index=blockFor(key)
        return if(index<0)null else lookup(cached(index),key)
    }
    /** Bounded batch: group queries by block, decode each at most once.
     * Exceptions/cancellation escape, never publish an incomplete result.
     */
    @Synchronized fun findAll(names:List<String>,checkpoint:()->Unit={}):Map<String,Value>{
        ensureOpen();require(names.size<=128)
        fun checkActive(){VerifiedCategoryCopy.checkCancelled();checkpoint()}
        checkActive()
        val groups=sortedMapOf<Int,MutableList<String>>()
        for(key in names){
            if(!keyAllowed(key))continue
            val index=blockFor(key)
            if(index>=0)groups.getOrPut(index){ArrayList()}.add(key)
        }
        val result=LinkedHashMap<String,Value>()
        for((index,keys) in groups){
            checkActive()
            val rows=cached(index)
            for(key in keys)lookup(rows,key)?.let{result[key]=it}
        }
        checkActive()
        return result
    }
    /** Raw metadata is deliberately not interpreted as category labels yet.
     * Strict UTF-8 and a bounded section; caller validates the JSON schema.
     */
    @Synchronized fun metadata():String{
        ensureOpen();VerifiedCategoryCopy.checkCancelled()
        file.seek(metadataOffset)
        return Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(readBytes(metadataLength))).toString()
    }
    /** Sequential validation/verification does not evict the query cache.
     * Visitor must not mutate or close this reader during traversal.
     */
    @Synchronized fun visitRows(visitor:(Row)->Unit):Long{
        ensureOpen()
        var count=0L
        for(i in blocks.indices){
            VerifiedCategoryCopy.checkCancelled()
            for(row in decode(i)){visitor(row);count++}
        }
        valid(count==packageCount,"Catalog row count mismatch")
        return count
    }
    @Synchronized internal fun retainedBlocks()=cache.size
    @Synchronized fun clearCache(){cache.clear()}
    @Synchronized override fun close(){
        if(closed)return
        closed=true;cache.clear();keys.clear();blocks.clear();file.close()
    }
    companion object{
        private const val HEADER=32
        private const val MAX_BLOCKS=100000
        private const val MAX_METADATA=8L*1024*1024
        fun open(path:File,cacheBlocks:Int=4):CompactCategoryReader{
            require(cacheBlocks in 0..8)
            val file=RandomAccessFile(path,"r")
            try{return CompactCategoryReader(file,cacheBlocks).also{it.initIndex()}}
            catch(t:Throwable){try{file.close()}catch(close:Exception){t.addSuppressed(close)};throw t}
        }
    }
}
