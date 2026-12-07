// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.graphics.Bitmap
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.Build
import android.os.SystemClock
import com.dpsmpx.dplauncher.core.ShortVideoPolicy
import java.io.Closeable
import java.io.File
import kotlin.math.*

/** Decode source samples in order. Never substitute a sync frame for a missing non-sync frame.
 * One bounded decoded bitmap at a time; used when old platform retrievers cannot seek reliably.
 */
internal class SequentialVideoFrames(source:File,firstUs:Long,private val deadline:Long):Closeable{
    private val extractor=MediaExtractor()
    private var codec:MediaCodec?=null
    private var started=false
    private var inputEnded=false
    private var outputEnded=false
    private var inputCount=0
    private var lastRequested=-1L
    private var rotation=0
    private var standard=0
    private var full=false
    private val info=MediaCodec.BufferInfo()
    init{
        try{
            extractor.setDataSource(source.absolutePath)
            val index=(0 until extractor.trackCount).firstOrNull{
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/")==true
            } ?: error("No source video")
            val format=extractor.getTrackFormat(index)
            val mime=requireNotNull(format.getString(MediaFormat.KEY_MIME))
            val w=format.getInteger(MediaFormat.KEY_WIDTH);val h=format.getInteger(MediaFormat.KEY_HEIGHT)
            require(w>0&&h>0&&w.toLong()*h<=ShortVideoPolicy.MAX_INPUT_PIXELS)
            rotation=if(format.containsKey(MediaFormat.KEY_ROTATION))format.getInteger(MediaFormat.KEY_ROTATION) else 0
            require(rotation in listOf(0,90,180,270))
            format.setInteger(MediaFormat.KEY_ROTATION,0)
            standard=if(format.containsKey(MediaFormat.KEY_COLOR_STANDARD))format.getInteger(MediaFormat.KEY_COLOR_STANDARD) else if(w>=1280||h>=720)1 else 2
            full=format.containsKey(MediaFormat.KEY_COLOR_RANGE)&&format.getInteger(MediaFormat.KEY_COLOR_RANGE)==MediaFormat.COLOR_RANGE_FULL
            if(format.containsKey(MediaFormat.KEY_COLOR_TRANSFER)){
                val transfer=format.getInteger(MediaFormat.KEY_COLOR_TRANSFER)
                require(transfer!=MediaFormat.COLOR_TRANSFER_ST2084&&transfer!=MediaFormat.COLOR_TRANSFER_HLG)
            }
            val candidates=MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter{!it.isEncoder}
                .sortedBy{if(Build.VERSION.SDK_INT>=29)!it.isSoftwareOnly else !it.name.startsWith("OMX.google.",ignoreCase=true)}
            val decoder=candidates.firstOrNull{
                val caps=runCatching{it.getCapabilitiesForType(mime)}.getOrNull()
                caps!=null&&MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible in caps.colorFormats
                    &&caps.videoCapabilities?.isSizeSupported(w,h)==true
            } ?: error("No compatible YUV decoder")
            format.setInteger(MediaFormat.KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            val c=MediaCodec.createByCodecName(decoder.name);codec=c
            c.configure(format,null,null,0);c.start();started=true
            extractor.selectTrack(index)
            extractor.seekTo(firstUs,MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        }catch(e:Throwable){close();throw e}
    }
    private fun checkBudget(){
        check(!Thread.currentThread().isInterrupted)
        check(SystemClock.elapsedRealtime()<deadline){"Sequential decode timeout"}
    }
    private fun bitmap(image:Image):Bitmap{
        require(image.format==ImageFormat.YUV_420_888&&image.planes.size==3)
        val rect=image.cropRect
        val w=rect.width();val h=rect.height()
        require(w>0&&h>0&&w.toLong()*h<=ShortVideoPolicy.MAX_INPUT_PIXELS)
        // Keep the intermediate bitmap no larger than the CPU output pixel budget.
        val factor=min(1.0,sqrt(ShortVideoPolicy.MAX_PIXELS.toDouble()/(w.toDouble()*h)))
        val outW=(w*factor).toInt().coerceAtLeast(1);val outH=(h*factor).toInt().coerceAtLeast(1)
        val pixels=IntArray(outW*outH)
        val planes=image.planes
        val buffers=planes.map{it.buffer}
        val positions=buffers.map{it.position()}
        val rows=planes.map{it.rowStride};val strides=planes.map{it.pixelStride}
        fun sample(plane:Int,x:Int,y:Int):Int{
            val index=positions[plane]+y*rows[plane]+x*strides[plane]
            require(index in positions[plane] until buffers[plane].limit())
            return buffers[plane].get(index).toInt() and 255
        }
        for(y in 0 until outH){
            checkBudget()
            val sy=rect.top+(y.toLong()*h/outH).toInt()
            for(x in 0 until outW){
                val sx=rect.left+(x.toLong()*w/outW).toInt()
                pixels[y*outW+x]=ShortVideoPolicy.yuvToRgb(sample(0,sx,sy),sample(1,sx/2,sy/2),sample(2,sx/2,sy/2),standard,full)
            }
        }
        val raw=Bitmap.createBitmap(pixels,outW,outH,Bitmap.Config.ARGB_8888)
        if(rotation==0)return raw
        return try{
            Bitmap.createBitmap(raw,0,0,outW,outH,Matrix().apply{postRotate(rotation.toFloat())},true)
                .also{if(it!==raw)raw.recycle()}
        }catch(e:Throwable){raw.recycle();throw e}
    }
    fun frame(pts:Long):Bitmap{
        require(pts>lastRequested);lastRequested=pts
        val c=requireNotNull(codec)
        while(!outputEnded){
            checkBudget()
            if(!inputEnded){
                val input=c.dequeueInputBuffer(5_000)
                if(input>=0){
                    val buffer=requireNotNull(c.getInputBuffer(input));buffer.clear()
                    val time=extractor.sampleTime
                    val length=extractor.readSampleData(buffer,0)
                    if(length<0){
                        c.queueInputBuffer(input,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputEnded=true
                    }else{
                        require(++inputCount<=ShortVideoPolicy.MAX_SOURCE_SAMPLES)
                        require(length<=buffer.capacity()&&extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_ENCRYPTED==0)
                        c.queueInputBuffer(input,0,length,time,0)
                        extractor.advance()
                    }
                }
            }
            val output=c.dequeueOutputBuffer(info,10_000)
            if(output==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){
                val format=c.outputFormat
                if(format.containsKey(MediaFormat.KEY_COLOR_STANDARD))standard=format.getInteger(MediaFormat.KEY_COLOR_STANDARD)
                if(format.containsKey(MediaFormat.KEY_COLOR_RANGE))full=format.getInteger(MediaFormat.KEY_COLOR_RANGE)==MediaFormat.COLOR_RANGE_FULL
                continue
            }
            if(output<0)continue
            try{
                outputEnded=info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM!=0
                if(info.size>0&&info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG==0){
                    val time=info.presentationTimeUs
                    if(time==pts){
                        val image=c.getOutputImage(output) ?: error("Decoder did not expose a YUV image")
                        // releaseOutputBuffer owns the codec image lifecycle.
                        return bitmap(image)
                    }
                    require(time<pts){"Missing requested source frame at $pts (next $time)"}
                }
            }finally{c.releaseOutputBuffer(output,false)}
        }
        error("Source ended before requested frame $pts")
    }
    override fun close(){
        val c=codec;codec=null
        if(started)runCatching{c?.stop()}
        started=false
        runCatching{c?.release()};runCatching{extractor.release()}
    }
}
