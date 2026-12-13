// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import com.dpsmpx.dplauncher.core.*
import java.io.File

/** Shared platform-only verification for both export paths, independent of Media3. */
internal object VideoOutputVerifier{
    /** Inspect actual output, not encoder settings; duration may differ by frame quantization.
     * Reject extra audio and unexpectedly long/short output before activation.
     */
    fun verify(output:File,size:Pair<Int,Int>,clip:VideoClip,options:VideoConversionOptions):VideoInfo{
        require(VideoConversionOptions.validDimensions(size))
        val info=VideoWallpaperStore.inspect(output)
        val meta=MediaMetadataRetriever()
        try{
            meta.setDataSource(output.absolutePath)
            val w=meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)!!.toInt()
            val h=meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)!!.toInt()
            val rotation=meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            require((if(rotation%180!=0)h to w else w to h)==size)
        }finally{meta.release()}
        val extractor=MediaExtractor()
        try{
            extractor.setDataSource(output.absolutePath)
            for(i in 0 until extractor.trackCount){
                require(extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME)?.startsWith("audio/")!=true)
            }
        }finally{extractor.release()}
        require(clip.acceptsOutput(info.durationUs,info.samples,options.fps)){"Output duration or frame budget differs from selected loop"}
        return info
    }
}
