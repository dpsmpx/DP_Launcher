// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

/** Copy only to an uncommitted candidate; caller owns durability/publication.
 * No unbounded allocations or writes beyond the trusted manifest length. */
internal object VerifiedCategoryCopy{
    const val DEFAULT_BUFFER=128*1024
    internal fun requireSpace(size:Long,available:Long?){
        require(size>0)
        check(available==null||available>=size){"Insufficient space for verified category candidate"}
    }
    fun checkCancelled(){if(Thread.currentThread().isInterrupted)throw InterruptedException()}
    fun hex(bytes:ByteArray):String{
        val digits="0123456789abcdef"
        return String(CharArray(bytes.size*2){index->
            val value=bytes[index/2].toInt() and 255
            digits[if(index%2==0)value ushr 4 else value and 15]
        })
    }
    fun copy(input:InputStream,output:OutputStream,size:Long,digest:String,bufferBytes:Int=DEFAULT_BUFFER):Long{
        require(size>0&&digest.length==64&&digest.all{it in '0'..'9'||it in 'a'..'f'})
        require(bufferBytes in 8192..512*1024)
        checkCancelled()
        val md=MessageDigest.getInstance("SHA-256")
        val buffer=ByteArray(minOf(bufferBytes.toLong(),size).toInt())
        var remaining=size
        var reads=0L
        while(remaining>0){
            checkCancelled()
            val requested=minOf(buffer.size.toLong(),remaining).toInt()
            val count=input.read(buffer,0,requested)
            check(count in 1..requested){"Incomplete category asset"}
            md.update(buffer,0,count)
            output.write(buffer,0,count)
            remaining-=count
            reads++
        }
        checkCancelled()
        check(input.read()==-1){"Trailing category asset bytes"}
        check(hex(md.digest())==digest){"Category SHA-256 mismatch"}
        checkCancelled()
        return reads
    }
}
