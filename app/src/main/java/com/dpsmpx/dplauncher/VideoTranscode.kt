// SPDX-License-Identifier: GPL-3.0-only
@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
package com.dpsmpx.dplauncher

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.effect.FrameDropEffect
import androidx.media3.effect.Presentation
import androidx.media3.transformer.*
import com.dpsmpx.dplauncher.core.*
import java.io.File

/** Single production and instrumented export path; caller owns main-thread lifecycle and cancellation. */
internal object VideoTranscode{
    fun create(context:Context,options:VideoConversionOptions,listener:Transformer.Listener,software:Boolean=false):Transformer{
        val encoder=DefaultEncoderFactory.Builder(context.applicationContext).setEnableFallback(false)
            .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(options.bitrateKbps*1000).build()).build()
        val decoder=DefaultDecoderFactory.Builder(context.applicationContext).setEnableDecoderFallback(true)
        if(software)decoder.setMediaCodecSelector(androidx.media3.exoplayer.mediacodec.MediaCodecSelector { mime,secure,tunneling->
            androidx.media3.exoplayer.mediacodec.MediaCodecSelector.DEFAULT.getDecoderInfos(mime,secure,tunneling)
                .sortedBy{!it.softwareOnly}
        })
        // Media3 1.8.1 wires a custom decoder through the asset loader, not Transformer.Builder.
        val loader=DefaultAssetLoaderFactory(context.applicationContext,decoder.build(),androidx.media3.common.util.Clock.DEFAULT,null)
        return Transformer.Builder(context.applicationContext).setVideoMimeType(MimeTypes.VIDEO_H264)
            .setAssetLoaderFactory(loader).setEncoderFactory(encoder).addListener(listener).build()
    }
    fun item(source:File,options:VideoConversionOptions,size:Pair<Int,Int>,clip:VideoClip):EditedMediaItem{
        require(source.isFile&&VideoConversionOptions.validDimensions(size))
        require(clip.startMs>=0&&clip.endMs>clip.startMs)
        val item=MediaItem.Builder().setUri(Uri.fromFile(source))
            .setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setStartPositionMs(clip.startMs)
                .setEndPositionMs(clip.endMs).build()).build()
        val effects=Effects(emptyList(),listOf(
            Presentation.createForWidthAndHeight(size.first,size.second,
                if(options.crop)Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP else Presentation.LAYOUT_SCALE_TO_FIT),
            FrameDropEffect.createDefaultFrameDropEffect(options.fps.toFloat())
        ))
        return EditedMediaItem.Builder(item).setRemoveAudio(true).setEffects(effects).build()
    }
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
