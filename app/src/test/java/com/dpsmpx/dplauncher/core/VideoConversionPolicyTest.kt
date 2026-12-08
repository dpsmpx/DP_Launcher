// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test
class VideoConversionPolicyTest{
    @Test fun screenDimensionsAndAspect(){
        val options=VideoConversionOptions()
        assertEquals(1080 to 2400,options.dimensions(1080,2400))
        assertEquals(2400 to 1080,options.dimensions(2400,1080))
        assertEquals(540 to 1200,options.copy(scale=50).dimensions(1080,2400))
        val (w,h)=options.dimensions(1441,3201)
        assertEquals(0,w%2);assertEquals(0,h%2)
        val (a,b)=options.dimensions(8000,6000)
        assertTrue(a<=VideoPolicy.MAX_SIDE&&b<=VideoPolicy.MAX_SIDE&&a.toLong()*b<=VideoPolicy.MAX_PIXELS)
    }
    @Test fun decodedYuvColorRangeAndMatrix(){
        assertEquals(0xff000000.toInt(),ShortVideoPolicy.yuvToRgb(16,128,128,2,false))
        assertEquals(0xffffffff.toInt(),ShortVideoPolicy.yuvToRgb(235,128,128,2,false))
        assertEquals(0xff000000.toInt(),ShortVideoPolicy.yuvToRgb(0,128,128,1,true))
        val red=ShortVideoPolicy.yuvToRgb(82,90,240,2,false)
        assertTrue(red ushr 16 and 255>=250)
        assertTrue(red ushr 8 and 255<=5&&red and 255<=5)
    }
    @Test fun shortFallbackBoundsTimestampOrderAndColors(){
        val clip=VideoClip(100,400)
        assertTrue(ShortVideoPolicy.eligible(128 to 192,clip,10))
        assertFalse(ShortVideoPolicy.eligible(1080 to 2400,clip,10))
        assertFalse(ShortVideoPolicy.eligible(128 to 192,VideoClip(0,60001),10))
        assertFalse(ShortVideoPolicy.eligible(128 to 192,clip,60))
        assertEquals(listOf(100_000L,200_000L,300_000L),ShortVideoPolicy.select(listOf(0L,400_000L,200_000L,100_000L,300_000L,100_000L),clip,10))
        val data=ByteArray(6)
        ShortVideoPolicy.rgbToI420(IntArray(4){0xffff0000.toInt()},2,2,data)
        assertTrue(data.take(4).all{(it.toInt() and 255)==82})
        assertEquals(90,data[4].toInt() and 255);assertEquals(240,data[5].toInt() and 255)
        ShortVideoPolicy.rgbToI420(IntArray(4){0xff000000.toInt()},2,2,data)
        assertTrue(data.take(4).all{(it.toInt() and 255)==16})
        assertEquals(128,data[4].toInt() and 255);assertEquals(128,data[5].toInt() and 255)
    }
    @Test fun minuteFallbackAndCompatibility(){
        val clip=VideoClip(0,60_000)
        assertTrue(ShortVideoPolicy.eligible(540 to 1200,clip,30))
        assertEquals(1800,ShortVideoPolicy.select((0 until 3600).map{it*16667L},clip,30).size)
        val (size,options)=ShortVideoPolicy.compatible(1080 to 2400,VideoConversionOptions(fps=60,bitrateKbps=12000,crop=false))
        assertTrue(ShortVideoPolicy.eligible(size,clip,options.fps))
        assertEquals(20,options.fps);assertEquals(2000,options.bitrateKbps);assertFalse(options.crop)
        assertEquals(900_000L,ShortVideoPolicy.timeoutMs(clip))
    }
    @Test fun outputMustMatchLoopAndFrameBudget(){
        val clip=VideoClip(1000,5000)
        assertTrue(clip.acceptsOutput(4_000_000,120,30))
        assertTrue(clip.acceptsOutput(3_900_000,117,30))
        assertFalse(clip.acceptsOutput(5_000_000,120,30))
        assertFalse(clip.acceptsOutput(2_000_000,60,30))
        assertFalse(clip.acceptsOutput(4_000_000,240,30))
        assertFalse(clip.acceptsOutput(4_000_000,0,30))
        assertTrue(VideoConversionOptions.validDimensions(1080 to 2400))
        assertFalse(VideoConversionOptions.validDimensions(1081 to 2400))
        assertFalse(VideoConversionOptions.validDimensions(4096 to 4096))
    }
    @Test fun fullOrTrimmedSelection(){
        VideoClip(0,600_000).validate(600_000)
        VideoClip(1234,5678).validate(10000)
        for(c in listOf(VideoClip(-1,100),VideoClip(100,100),VideoClip(0,10001),VideoClip(300,100)))
            assertTrue(runCatching{c.validate(10000)}.isFailure)
        assertTrue(runCatching{VideoClip(0,1_800_001).validate(2_000_000)}.isFailure)
        assertEquals(500_000L,VideoConversionOptions(bitrateKbps=4000).estimateBytes(1000))
    }
}
