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

    fun read(file:AtomicFile,limit:Int):ByteArray =
        file.openRead().use{readBounded(it,limit)}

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
        check(read(file,limit).contentEquals(bytes)){"Committed file verification failed"}
    }
}
