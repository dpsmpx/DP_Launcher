// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.util.AtomicFile
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream

/** Bounded private-file IO; never interpret an unreadable committed file as an empty store. */
internal object PrivateStorage {
    fun committed(file:AtomicFile)=file.baseFile.exists()||File(file.baseFile.path+".bak").exists()

    fun readBounded(input:InputStream,limit:Int):ByteArray {
        require(limit>0)
        val out=ByteArrayOutputStream()
        val buffer=ByteArray(8192)
        while(true){
            val n=input.read(buffer)
            if(n<0)break
            require(n>0&&n<=limit-out.size()){"Storage size limit exceeded"}
            out.write(buffer,0,n)
        }
        return out.toByteArray()
    }

    /** FileInputStream size is taken after AtomicFile has recovered its backup.
     * Allocate exactly once and reject a short or growing file rather than
     * returning a partial snapshot. Unknown-length streams use readBounded. */
    fun read(file:AtomicFile,limit:Int):ByteArray {
        require(limit>0)
        return file.openRead().use{input->
            val size=input.channel.size()
            require(size in 0..limit.toLong()){"Storage size limit exceeded"}
            val bytes=ByteArray(size.toInt())
            var offset=0
            while(offset<bytes.size){
                val count=input.read(bytes,offset,bytes.size-offset)
                check(count>0){"Storage changed during read"}
                offset+=count
            }
            check(input.read()==-1){"Storage changed during read"}
            bytes
        }
    }

    /** Compare every byte, including EOF, without allocating a second copy of
     * the committed file. This is not a hash or a size-only verification. */
    internal fun matches(input:InputStream,expected:ByteArray):Boolean{
        val buffer=ByteArray(8192)
        var offset=0
        while(offset<expected.size){
            val count=input.read(buffer,0,minOf(buffer.size,expected.size-offset))
            if(count<=0)return false
            for(i in 0 until count)if(buffer[i]!=expected[offset+i])return false
            offset+=count
        }
        return input.read()==-1
    }

    fun write(file:AtomicFile,bytes:ByteArray,limit:Int,beforeCommit:()->Unit={}){
        require(bytes.size in 1..limit)
        val stream=file.startWrite()
        try{
            stream.write(bytes)
            // AtomicFile.finishWrite may only log an fsync failure on some Android versions.
            stream.fd.sync()
            beforeCommit()
        }catch(e:Exception){file.failWrite(stream);throw e}
        file.finishWrite(stream)
        check(file.openRead().use{matches(it,bytes)}){"Committed file verification failed"}
    }
}
