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
