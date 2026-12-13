// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.media.MediaExtractor
import android.media.MediaFormat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.VideoClip
import com.dpsmpx.dplauncher.core.VideoConversionOptions
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class ShortVideoSourceTest{
    @Test fun scansActualPresentationOrderAndTrim(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val source=File.createTempFile("video-timeline-",".mp4",context.cacheDir)
        try{
            val bytes=VideoWallpaperTest().fixture()
            source.writeBytes(bytes)
            val actual=ArrayList<Long>()
            val reader=MediaExtractor()
            try{
                reader.setDataSource(source.absolutePath)
                val track=(0 until reader.trackCount).first{
                    reader.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/")==true
                }
                reader.selectTrack(track)
                while(reader.sampleTrackIndex>=0){
                    actual.add(reader.sampleTime)
                    if(!reader.advance())break
                }
            }finally{reader.release()}
            val sorted=actual.distinct().sorted()
            assertEquals(5,sorted.size)
            assertTrue(sorted.first()>=0)
            val full=VideoClip(sorted.first()/1000,sorted.last()/1000+100)
            assertEquals(sorted,ShortVideoSource.timestamps(source,full,10))
            val inner=VideoClip(sorted[1]/1000,sorted[3]/1000+1)
            assertEquals(sorted.subList(1,4),ShortVideoSource.timestamps(source,inner,10))
            assertArrayEquals(bytes,source.readBytes())
        }finally{source.delete()}
    }
    @Test fun rejectsInvalidInputsBeforeSelectingCodec(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val source=File.createTempFile("video-invalid-",".mp4",context.cacheDir)
        try{
            source.writeBytes(ByteArray(32))
            assertThrows(IllegalArgumentException::class.java){ShortVideoSource.timestamps(source,VideoClip(-1,500),10)}
            assertThrows(IllegalArgumentException::class.java){ShortVideoSource.timestamps(source,VideoClip(0,60001),10)}
            assertThrows(IllegalArgumentException::class.java){ShortVideoSource.timestamps(source,VideoClip(0,500),60)}
            assertTrue(runCatching{ShortVideoSource.timestamps(source,VideoClip(0,500),10)}.isFailure)
            assertArrayEquals(ByteArray(32),source.readBytes())
        }finally{source.delete()}
    }
    @Test fun avcConfigurationPreservesRequestedProfile(){
        val options=VideoConversionOptions(fps=10,bitrateKbps=500)
        val selected=AvcBufferEncoder.select(128,192,options.fps)
        val format=AvcBufferEncoder.format(128,192,options,selected)
        assertTrue(selected.name.isNotBlank())
        assertEquals("video/avc",format.getString(MediaFormat.KEY_MIME))
        assertEquals(128,format.getInteger(MediaFormat.KEY_WIDTH))
        assertEquals(192,format.getInteger(MediaFormat.KEY_HEIGHT))
        assertEquals(10,format.getInteger(MediaFormat.KEY_FRAME_RATE))
        assertEquals(500000,format.getInteger(MediaFormat.KEY_BIT_RATE))
        assertEquals(selected.color,format.getInteger(MediaFormat.KEY_COLOR_FORMAT))
        assertEquals(MediaFormat.COLOR_RANGE_LIMITED,format.getInteger(MediaFormat.KEY_COLOR_RANGE))
    }
}
