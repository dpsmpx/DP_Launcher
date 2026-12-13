// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Owns the validated on-disk index and a primitive offset table.
 * No per-block String, byte array or descriptor object is retained.
 * The input bytes are exclusively owned by this index.
 */
internal class CompactCategoryIndex private constructor(
    private val bytes:ByteArray,private val positions:IntArray,val packageCount:Long
){
    private val buffer=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    val size:Int get()=positions.size
    private fun length(i:Int)=bytes[positions[i]].toInt() and 255
    private fun fields(i:Int)=positions[i]+1+length(i)
    fun offset(i:Int)=buffer.getLong(fields(i))
    fun packed(i:Int)=buffer.getInt(fields(i)+8)
    fun raw(i:Int)=buffer.getInt(fields(i)+12)
    fun rows(i:Int)=buffer.getShort(fields(i)+16).toInt() and 65535
    fun payloadBytes()=bytes.size+positions.size*4

    private fun compare(i:Int,key:String):Int{
        val n=length(i)
        val start=positions[i]+1
        for(j in 0 until minOf(n,key.length)){
            val diff=bytes[start+j].toInt()-key[j].code
            if(diff!=0)return diff
        }
        return n-key.length
    }
    /** Compare a decoded ASCII key with the first key in an index entry. */
    fun compareKey(key:ByteArray,start:Int,n:Int,i:Int):Int{
        val other=length(i)
        val p=positions[i]+1
        for(j in 0 until minOf(n,other)){
            val diff=key[start+j].toInt()-bytes[p+j].toInt()
            if(diff!=0)return diff
        }
        return n-other
    }
    fun blockFor(key:String):Int{
        var low=0
        var high=size-1
        while(low<=high){
            val mid=(low+high) ushr 1
            val order=compare(mid,key)
            when{
                order<0->low=mid+1
                order>0->high=mid-1
                else->return mid
            }
        }
        return high
    }
    companion object{
        private fun valid(condition:Boolean,message:String){if(!condition)throw IOException(message)}
        fun parse(bytes:ByteArray,count:Int,blockSize:Int,dataStart:Long,indexOffset:Long):CompactCategoryIndex{
            valid(count in 1..100000&&(blockSize==64||blockSize==128||blockSize==512),"Invalid index dimensions")
            valid(bytes.size.toLong() in count*20L..count*274L&&dataStart>=0&&indexOffset>dataStart,"Invalid index length")
            val positions=IntArray(count)
            val index=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            var next=dataStart
            var previousStart=0
            var previousLength=0
            var packages=0L
            repeat(count){i->
                VerifiedCategoryCopy.checkCancelled()
                valid(index.remaining()>=1,"Truncated index")
                positions[i]=index.position()
                val n=index.get().toInt() and 255
                valid(n>0&&index.remaining()>=n+18,"Truncated index entry")
                val start=index.position()
                for(j in start until start+n)valid(bytes[j].toInt() in 1..127,"Invalid ASCII key")
                if(i>0){
                    var order=0
                    for(j in 0 until minOf(n,previousLength)){
                        order=bytes[start+j].toInt()-bytes[previousStart+j].toInt()
                        if(order!=0)break
                    }
                    if(order==0)order=n-previousLength
                    valid(order>0,"Invalid index key order")
                }
                index.position(start+n)
                val offset=index.long
                val packed=index.int
                val raw=index.int
                val rows=index.short.toInt() and 65535
                valid(offset==next&&rows in 1..blockSize&&(i==count-1||rows==blockSize)&&
                    raw in rows*5..rows*259&&packed in 1..raw+1024&&offset<=indexOffset-packed,"Invalid index entry")
                next=offset+packed
                packages+=rows
                previousStart=start
                previousLength=n
            }
            valid(!index.hasRemaining()&&next==indexOffset,"Invalid index boundaries")
            return CompactCategoryIndex(bytes,positions,packages)
        }
    }
}
