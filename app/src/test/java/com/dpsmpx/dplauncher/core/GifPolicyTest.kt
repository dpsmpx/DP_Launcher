// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test
class GifPolicyTest{
    private fun fixture()=java.util.Base64.getDecoder().decode("R0lGODlhBAAEAIEAAP8AAAAAAAAAAAAAACH/C05FVFNDQVBFMi4wAwEAAAAh+QQAFAAAACwAAAAABAAEAAAICQABCBxIsCCAgAAh+QQBFAABACwAAAAABAAEAIEAAP8AAAAAAAAAAAAICQABCBxIsCCAgAA7")
    @Test fun validatesTwoFrameGif(){
        assertEquals(GifInfo(4,4,2),GifPolicy.inspect(fixture()))
    }
    @Test fun rejectsTruncatedAndOversized(){
        val data=fixture()
        for(i in 0 until data.size)assertTrue(runCatching{GifPolicy.inspect(data.copyOf(i))}.isFailure)
        val huge=data.copyOf();huge[6]=0;huge[7]=8
        assertTrue(runCatching{GifPolicy.inspect(huge)}.isFailure)
        assertTrue(runCatching{GifPolicy.inspect(ByteArray(GifPolicy.MAX_BYTES+1))}.isFailure)
    }
    @Test fun readIsBoundedAndTimeLoops(){
        assertArrayEquals(fixture(),GifPolicy.read(fixture().inputStream()))
        assertTrue(runCatching{GifPolicy.read(ByteArray(GifPolicy.MAX_BYTES+1).inputStream())}.isFailure)
        assertEquals(100,GifPolicy.time(500,400,100))
        assertEquals(200,GifPolicy.time(500,400,200))
        assertEquals(0,GifPolicy.time(Long.MAX_VALUE,400,0))
        assertTrue(GifPolicy.time(Long.MAX_VALUE,400,200) in 0..399)
    }
}
