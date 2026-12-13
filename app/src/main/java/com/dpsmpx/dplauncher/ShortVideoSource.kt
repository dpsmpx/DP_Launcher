// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.media.MediaExtractor
import android.media.MediaFormat
import com.dpsmpx.dplauncher.core.ShortVideoPolicy
import com.dpsmpx.dplauncher.core.VideoClip
import com.dpsmpx.dplauncher.core.VideoPolicy
import java.io.File

/** Bounded presentation-timestamp scan for the platform SDR export path. */
internal object ShortVideoSource{
    fun timestamps(source:File,clip:VideoClip,fps:Int):List<Long>{
        require(source.isFile&&clip.startMs in 0..VideoPolicy.MAX_SOURCE_DURATION_MS&&clip.endMs<=VideoPolicy.MAX_SOURCE_DURATION_MS)
        require(clip.durationMs in 1..ShortVideoPolicy.MAX_MS&&fps in 1..30)
        check(!Thread.currentThread().isInterrupted)
        val extractor=MediaExtractor()
        try{
            extractor.setDataSource(source.absolutePath)
            val index=(0 until extractor.trackCount).firstOrNull{
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/")==true
            } ?: error("No source video")
            val format=extractor.getTrackFormat(index)
            val w=format.getInteger(MediaFormat.KEY_WIDTH);val h=format.getInteger(MediaFormat.KEY_HEIGHT)
            require(w>0&&h>0&&w.toLong()*h<=ShortVideoPolicy.MAX_INPUT_PIXELS)
            if(format.containsKey(MediaFormat.KEY_COLOR_TRANSFER)){
                val transfer=format.getInteger(MediaFormat.KEY_COLOR_TRANSFER)
                require(transfer!=MediaFormat.COLOR_TRANSFER_ST2084&&transfer!=MediaFormat.COLOR_TRANSFER_HLG){"HDR requires primary converter"}
            }
            extractor.selectTrack(index)
            extractor.seekTo(clip.startMs*1000,MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val list=ArrayList<Long>()
            // Decode order may differ from presentation order: retain a bounded lookahead.
            val end=clip.endMs*1000
            var past=0
            while(extractor.sampleTrackIndex>=0){
                check(!Thread.currentThread().isInterrupted)
                val pts=extractor.sampleTime
                if(pts>=end){if(++past>32)break}else past=0
                list.add(pts);require(list.size<=ShortVideoPolicy.MAX_SOURCE_SAMPLES)
                if(!extractor.advance())break
            }
            return ShortVideoPolicy.select(list,clip,fps)
        }finally{extractor.release()}
    }
}
