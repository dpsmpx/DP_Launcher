// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import java.io.IOException

/** Decoded block uses one ASCII arena, primitive offsets and packed IDs.
 * Lookup allocates a Value only on a hit; traversal materializes one Row at a time.
 * The arena is independent of the reader's reusable inflate buffer.
 */
internal class CompactCategoryBlock private constructor(
    private val arena:ByteArray,private val offsets:IntArray,private val ids:ShortArray
){
    val size:Int get()=ids.size
    private fun compare(index:Int,key:String):Int{
        val start=offsets[index]
        val length=offsets[index+1]-start
        val common=minOf(length,key.length)
        for(i in 0 until common){
            val diff=arena[start+i].toInt()-key[i].code
            if(diff!=0)return diff
        }
        return length-key.length
    }
    private fun value(index:Int):CompactCategoryReader.Value{
        val id=ids[index].toInt() and 65535
        return CompactCategoryReader.Value(id ushr 8,id and 255)
    }
    fun find(key:String):CompactCategoryReader.Value?{
        var low=0
        var high=size-1
        while(low<=high){
            val mid=(low+high) ushr 1
            val order=compare(mid,key)
            when{
                order<0->low=mid+1
                order>0->high=mid-1
                else->return value(mid)
            }
        }
        return null
    }
    fun row(index:Int)=CompactCategoryReader.Row(
        String(arena,offsets[index],offsets[index+1]-offsets[index],Charsets.US_ASCII),value(index))
    internal fun payloadBytes()=arena.size+offsets.size*4+ids.size*2

    companion object{
        private fun valid(condition:Boolean,message:String){if(!condition)throw IOException(message)}
        fun decode(raw:ByteArray,rawSize:Int,count:Int,first:String,next:String?):CompactCategoryBlock{
            val decoded=decodeRows(raw,rawSize,count)
            valid(decoded.compare(0,first)==0&&(next==null||decoded.compare(count-1,next)<0),"Invalid block boundary")
            return decoded
        }
        fun decodeIndexed(raw:ByteArray,rawSize:Int,count:Int,index:CompactCategoryIndex,entry:Int):CompactCategoryBlock{
            val decoded=decodeRows(raw,rawSize,count)
            val offsets=decoded.offsets
            val arena=decoded.arena
            valid(index.compareKey(arena,0,offsets[1],entry)==0&&
                (entry==index.size-1||index.compareKey(arena,offsets[count-1],offsets[count]-offsets[count-1],entry+1)<0),"Invalid block boundary")
            return decoded
        }
        private fun decodeRows(raw:ByteArray,rawSize:Int,count:Int):CompactCategoryBlock{
            valid(count in 1..512&&rawSize in count*5..count*259&&rawSize<=raw.size,"Invalid block length")
            val limit=count*255
            var arena=ByteArray(minOf(limit,maxOf(rawSize,256)))
            val offsets=IntArray(count+1)
            val ids=ShortArray(count)
            var pos=0
            var used=0
            for(i in 0 until count){
                if(i%128==0)VerifiedCategoryCopy.checkCancelled()
                valid(pos+4<=rawSize,"Truncated app row")
                val prefix=raw[pos++].toInt() and 255
                val suffix=raw[pos++].toInt() and 255
                val category=raw[pos++].toInt() and 255
                val source=raw[pos++].toInt() and 255
                val previousStart=if(i==0)0 else offsets[i-1]
                val previousLength=used-previousStart
                val length=prefix+suffix
                valid(prefix<=previousLength&&suffix>0&&length<=255&&pos+suffix<=rawSize&&
                    category>0&&source>0,"Invalid app row")
                for(j in pos until pos+suffix)valid(raw[j].toInt() in 1..127,"Invalid ASCII key")
                val end=used+length
                valid(end<=limit,"Decoded key arena exceeds limit")
                if(end>arena.size)arena=arena.copyOf(minOf(limit,maxOf(end,arena.size*2)))
                if(prefix>0)arena.copyInto(arena,used,previousStart,previousStart+prefix)
                raw.copyInto(arena,used+prefix,pos,pos+suffix)
                if(i>0){
                    var order=0
                    // The declared prefix already matches. Compare the remaining bytes,
                    // including non-maximal prefix encodings, exactly as ASCII strings.
                    for(j in prefix until minOf(previousLength,length)){
                        order=arena[used+j].toInt()-arena[previousStart+j].toInt()
                        if(order!=0)break
                    }
                    if(order==0)order=length-previousLength
                    valid(order>0,"Invalid row order")
                }
                offsets[i]=used
                used=end
                ids[i]=((category shl 8) or source).toShort()
                pos+=suffix
            }
            offsets[count]=used
            valid(pos==rawSize,"Invalid block boundary")
            return CompactCategoryBlock(if(used==arena.size)arena else arena.copyOf(used),offsets,ids)
        }
    }
}
