// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import com.dpsmpx.dplauncher.core.I420InputWriter
import com.dpsmpx.dplauncher.core.VideoConversionOptions

/** Platform AVC encoder capability selection, configuration and input transfer.
 * Codec/muxer lifecycle remains the responsibility of the exporter.
 */
internal object AvcBufferEncoder{
    private const val MIME="video/avc"
    private const val PLANAR=MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar
    private const val FLEXIBLE=MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible
    private const val SEMI=MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar
    data class Encoder(val name:String,val color:Int)
    fun select(w:Int,h:Int,fps:Int):Encoder{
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
    fun format(w:Int,h:Int,options:VideoConversionOptions,selected:Encoder):MediaFormat{
        return MediaFormat.createVideoFormat(MIME,w,h).apply{
            setInteger(MediaFormat.KEY_COLOR_FORMAT,selected.color)
            setInteger(MediaFormat.KEY_BIT_RATE,options.bitrateKbps*1000)
            setInteger(MediaFormat.KEY_FRAME_RATE,options.fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL,1)
            setInteger(MediaFormat.KEY_COLOR_STANDARD,MediaFormat.COLOR_STANDARD_BT601_NTSC)
            setInteger(MediaFormat.KEY_COLOR_RANGE,MediaFormat.COLOR_RANGE_LIMITED)
            setInteger(MediaFormat.KEY_COLOR_TRANSFER,MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
        }
    }
    fun queueFrame(codec:MediaCodec,index:Int,color:Int,bytes:ByteArray,w:Int,h:Int,pts:Long,inputWriter:I420InputWriter){
        if(color==FLEXIBLE){
            val image=codec.getInputImage(index) ?: error("Encoder has no YUV input image")
            require(image.planes.size==3&&image.width==w&&image.height==h)
            fun plane(i:Int)=image.planes[i].let{I420InputWriter.Plane(it.buffer,it.rowStride,it.pixelStride)}
            inputWriter.flexible(bytes,plane(0),plane(1),plane(2))
        }else{
            val buffer=codec.getInputBuffer(index) ?: error("No encoder buffer")
            buffer.clear()
            inputWriter.packed(bytes,buffer,planar=color==PLANAR)
        }
        codec.queueInputBuffer(index,0,bytes.size,pts,0)
    }
}
