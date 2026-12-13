// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.media.MediaCodec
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
    fun export(source:File,output:File,options:VideoConversionOptions,size:Pair<Int,Int>,clip:VideoClip,progress:(Int)->Unit={}){
        require(ShortVideoPolicy.eligible(size,clip,options.fps))
        require(source.isFile&&source.canonicalFile!=output.canonicalFile)
        if(output.exists())check(output.delete())
        val (w,h)=size
        val times=ShortVideoSource.timestamps(source,clip,options.fps)
        val selected=AvcBufferEncoder.select(w,h,options.fps)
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
            val inputWriter=I420InputWriter(w,h)
            val format=AvcBufferEncoder.format(w,h,options,selected)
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
                            AvcBufferEncoder.queueFrame(enc,input,selected.color,yuv,w,h,times[next]-times.first(),inputWriter)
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
