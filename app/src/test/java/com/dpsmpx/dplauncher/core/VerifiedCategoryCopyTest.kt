// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.IOException
import java.security.MessageDigest
import org.junit.Assert.*
import org.junit.Test

class VerifiedCategoryCopyTest{
    private fun hash(bytes:ByteArray)=VerifiedCategoryCopy.hex(MessageDigest.getInstance("SHA-256").digest(bytes))
    @Test fun exactCopyWithFragmentedReadsAndBoundaries(){
        for(size in listOf(1,8191,131072,131073,262177)){
            val bytes=ByteArray(size){(it*31).toByte()}
            val input=object:ByteArrayInputStream(bytes){
                override fun read(b:ByteArray,off:Int,len:Int)=super.read(b,off,minOf(len,4093))
            }
            val out=ByteArrayOutputStream()
            VerifiedCategoryCopy.copy(input,out,size.toLong(),hash(bytes))
            assertArrayEquals(bytes,out.toByteArray())
        }
    }
    @Test fun wrongLengthOrDigestNeverSucceedsOrWritesBeyondManifest(){
        val bytes=ByteArray(20){it.toByte()}
        for(size in listOf(19L,21L)){
            val out=ByteArrayOutputStream()
            assertTrue(runCatching{VerifiedCategoryCopy.copy(bytes.inputStream(),out,size,hash(bytes))}.isFailure)
            assertTrue(out.size().toLong()<=size)
        }
        val out=ByteArrayOutputStream()
        assertTrue(runCatching{VerifiedCategoryCopy.copy(bytes.inputStream(),out,20,"0".repeat(64))}.isFailure)
        assertEquals(20,out.size())
    }
    @Test fun rejectsZeroProgressAndPropagatesWriteFailure(){
        val input=object:InputStream(){
            override fun read()=0
            override fun read(b:ByteArray,off:Int,len:Int)=0
        }
        assertTrue(runCatching{VerifiedCategoryCopy.copy(input,ByteArrayOutputStream(),1,"0".repeat(64))}.isFailure)
        val out=object:OutputStream(){override fun write(b:Int){throw IOException("disk full")}}
        val bytes=byteArrayOf(1,2)
        assertTrue(runCatching{VerifiedCategoryCopy.copy(bytes.inputStream(),out,2,hash(bytes))}.exceptionOrNull() is IOException)
    }
    @Test fun cancellationBeforeCopyLeavesOutputUntouched(){
        val bytes=byteArrayOf(1)
        val out=ByteArrayOutputStream()
        Thread.currentThread().interrupt()
        try{
            assertTrue(runCatching{VerifiedCategoryCopy.copy(bytes.inputStream(),out,1,hash(bytes))}.exceptionOrNull() is InterruptedException)
            assertEquals(0,out.size())
            assertTrue(Thread.currentThread().isInterrupted)
        }finally{Thread.interrupted()}
    }
}
