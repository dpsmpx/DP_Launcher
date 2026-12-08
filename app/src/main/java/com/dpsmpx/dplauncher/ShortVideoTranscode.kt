// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.os.SystemClock
import com.dpsmpx.dplauncher.core.*
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.*

/** Bounded, silent, local fallback after a surface-based exporter stalls.
 * Decode real frames through the platform retriever; encode CPU YUV buffers, without a GL surface.
 * Supports bounded SDR loops up to one minute. No invented frames or changed output settings.
 */
internal object ShortVideoTranscode{
    private const val MIME="video/avc"
    private const val PLANAR=MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar
    private const val FLEXIBLE=MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible
    private const val SEMI=MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar
    private data class Encoder(val name:String,val color:Int)
    private fun encoder(w:Int,h:Int,fps:Int):Encoder{
        val candidates=MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter{it.isEncoder&&(android.os.Build.VERSION.SDK_INT<29||!it.isAlias)}
            .sortedBy{if(android.os.Build.VERSION.SDK_INT>=29)!it.isSoftwareOnly else !it.name.startsWith("OMX.google.",ignoreCase=true)}
        for(info in candidates){
            val caps=runCatching{info.getCapabilitiesForType(MIME)}.getOrNull() ?: continue
            if(caps.videoCapabilities?.areSizeAndRateSupported(w,h,fps.toDouble())!=true)continue
            val color=listOf(PLANAR,SEMI,FLEXIBLE).firstOrNull{it in caps.colorFormats} ?: continue
            return Encoder(info.name,color)
        }
        error("No compatible buffer-input AVC encoder")
    }
    private fun timestamps(source:File,clip:VideoClip,fps:Int):List<Long>{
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
    private fun fillPlane(buffer:ByteBuffer,rowStride:Int,pixelStride:Int,bytes:ByteArray,offset:Int,w:Int,h:Int){
        val base=buffer.position()
        require(rowStride>=w&&pixelStride>=1)
        for(y in 0 until h)for(x in 0 until w)buffer.put(base+y*rowStride+x*pixelStride,bytes[offset+y*w+x])
    }
    private fun queueFrame(codec:MediaCodec,index:Int,color:Int,bytes:ByteArray,w:Int,h:Int,pts:Long){
        val area=w*h
        if(color==FLEXIBLE){
            val image=codec.getInputImage(index) ?: error("Encoder has no YUV input image")
            require(image.planes.size==3&&image.width==w&&image.height==h)
            for(i in 0..2){
                val plane=image.planes[i]
                fillPlane(plane.buffer,plane.rowStride,plane.pixelStride,bytes,
                    if(i==0)0 else area+(i-1)*area/4,if(i==0)w else w/2,if(i==0)h else h/2)
            }
        }else{
            val buffer=codec.getInputBuffer(index) ?: error("No encoder buffer")
            buffer.clear();require(buffer.remaining()>=bytes.size)
            if(color==PLANAR)buffer.put(bytes) else {
                buffer.put(bytes,0,area)
                for(i in 0 until area/4){buffer.put(bytes[area+i]);buffer.put(bytes[area+area/4+i])}
            }
        }
        codec.queueInputBuffer(index,0,bytes.size,pts,0)
    }
    fun export(source:File,output:File,options:VideoConversionOptions,size:Pair<Int,Int>,clip:VideoClip,progress:(Int)->Unit={}){
        require(ShortVideoPolicy.eligible(size,clip,options.fps))
        require(source.isFile&&source.canonicalFile!=output.canonicalFile)
        if(output.exists())check(output.delete())
        val (w,h)=size
        val times=timestamps(source,clip,options.fps)
        val selected=encoder(w,h,options.fps)
        val retriever=MediaMetadataRetriever()
        var sequential:SequentialVideoFrames?=null
        var bitmap:Bitmap?=null
        var codec:MediaCodec?=null
        var muxer:MediaMuxer?=null
        var started=false
        var muxing=false
        var success=false
        try{
            retriever.setDataSource(source.absolutePath)
            val deadline=SystemClock.elapsedRealtime()+ShortVideoPolicy.timeoutMs(clip)
            if(android.os.Build.VERSION.SDK_INT<28||clip.durationMs>10_000L)sequential=SequentialVideoFrames(source,times.first(),deadline)
            val target=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);bitmap=target
            val canvas=Canvas(target);val paint=Paint(Paint.FILTER_BITMAP_FLAG)
            val pixels=IntArray(w*h);val yuv=ByteArray(w*h*3/2)
            val format=MediaFormat.createVideoFormat(MIME,w,h).apply{
                setInteger(MediaFormat.KEY_COLOR_FORMAT,selected.color)
                setInteger(MediaFormat.KEY_BIT_RATE,options.bitrateKbps*1000)
                setInteger(MediaFormat.KEY_FRAME_RATE,options.fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL,1)
                setInteger(MediaFormat.KEY_COLOR_STANDARD,MediaFormat.COLOR_STANDARD_BT601_NTSC)
                setInteger(MediaFormat.KEY_COLOR_RANGE,MediaFormat.COLOR_RANGE_LIMITED)
                setInteger(MediaFormat.KEY_COLOR_TRANSFER,MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
            }
            val enc=MediaCodec.createByCodecName(selected.name);codec=enc
            enc.configure(format,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE)
            enc.start();started=true
            val writer=MediaMuxer(output.absolutePath,MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);muxer=writer
            var next=0;var track=-1;var sentEos=false;var receivedEos=false;var written=0
            val info=MediaCodec.BufferInfo()
            var lastPts=-1L
            while(!receivedEos){
                check(!Thread.currentThread().isInterrupted)
                check(SystemClock.elapsedRealtime()<deadline){"CPU transcode timeout"}
                require(output.length()<=VideoPolicy.MAX_BYTES)
                val out=enc.dequeueOutputBuffer(info,10_000)
                when{
                    out==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED->{
                        check(!muxing);track=writer.addTrack(enc.outputFormat);writer.start();muxing=true
                    }
                    out>=0->{
                        try{
                            val config=info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG!=0
                            if(!config&&info.size>0){
                                check(muxing&&info.presentationTimeUs>=lastPts)
                                val buffer=enc.getOutputBuffer(out) ?: error("No encoded buffer")
                                buffer.position(info.offset);buffer.limit(info.offset+info.size)
                                writer.writeSampleData(track,buffer,info);lastPts=info.presentationTimeUs;written++
                            }
                            receivedEos=info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM!=0
                        }finally{enc.releaseOutputBuffer(out,false)}
                    }
                }
                if(!sentEos){
                    val input=enc.dequeueInputBuffer(10_000)
                    if(input>=0){
                        if(next==times.size){
                            enc.queueInputBuffer(input,0,0,clip.durationMs*1000,MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            sentEos=true
                        }else{
                            val pts=times[next]
                            val frame=sequential?.frame(pts) ?: run{
                                val retrieved=runCatching{retriever.getFrameAtTime(pts,MediaMetadataRetriever.OPTION_CLOSEST)}.getOrNull()
                                retrieved ?: SequentialVideoFrames(source,pts,deadline).let{reader->
                                    sequential=reader
                                    reader.frame(pts)
                                }
                            }
                            try{
                                require(frame.width.toLong()*frame.height<=ShortVideoPolicy.MAX_INPUT_PIXELS)
                                val scale=if(options.crop)max(w.toFloat()/frame.width,h.toFloat()/frame.height)else min(w.toFloat()/frame.width,h.toFloat()/frame.height)
                                val dw=frame.width*scale;val dh=frame.height*scale
                                canvas.drawColor(Color.BLACK)
                                canvas.drawBitmap(frame,null,RectF((w-dw)/2,(h-dh)/2,(w+dw)/2,(h+dh)/2),paint)
                            }finally{frame.recycle()}
                            target.getPixels(pixels,0,w,0,0,w,h)
                            ShortVideoPolicy.rgbToI420(pixels,w,h,yuv)
                            queueFrame(enc,input,selected.color,yuv,w,h,times[next]-times.first())
                            next++;progress(next*99/times.size)
                        }
                    }
                }
            }
            check(muxing&&written==times.size)
            // An empty EOS sample explicitly specifies the last video sample's duration.
            val endInfo=MediaCodec.BufferInfo().apply{set(0,0,clip.durationMs*1000,MediaCodec.BUFFER_FLAG_END_OF_STREAM)}
            writer.writeSampleData(track,ByteBuffer.allocate(0),endInfo)
            writer.stop();muxing=false
            success=true
        }finally{
            if(started)runCatching{codec?.stop()}
            runCatching{codec?.release()}
            if(muxing)runCatching{muxer?.stop()}
            runCatching{muxer?.release()}
            runCatching{sequential?.close()}
            runCatching{retriever.release()}
            bitmap?.recycle()
            if(!success)output.delete()
        }
        progress(100)
    }
}
