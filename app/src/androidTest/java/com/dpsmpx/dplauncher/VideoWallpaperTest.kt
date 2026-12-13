// SPDX-License-Identifier: GPL-3.0-only
@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
package com.dpsmpx.dplauncher
import androidx.media3.transformer.Composition
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import com.dpsmpx.dplauncher.core.VideoClip
import com.dpsmpx.dplauncher.core.VideoConversionOptions
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
@RunWith(AndroidJUnit4::class)
class VideoWallpaperTest{
    private val metricsTag="DPMediaQA"
    private fun reportExport(path:String,status:String,started:Long,cpuStarted:Long,output:java.io.File){
        val elapsed=android.os.SystemClock.elapsedRealtimeNanos()-started
        val cpu=android.os.Process.getElapsedCpuTime()-cpuStarted
        android.util.Log.i(metricsTag,"DP_VIDEO_EXPORT path=$path status=$status wall_ns=$elapsed process_cpu_ms=$cpu bytes=${output.length()} pss_kib=${android.os.Debug.getPss()}")
    }
    private fun measuredFallback(label:String,source:java.io.File,output:java.io.File,options:VideoConversionOptions,size:Pair<Int,Int>,clip:VideoClip){
        val started=android.os.SystemClock.elapsedRealtimeNanos()
        val cpu=android.os.Process.getElapsedCpuTime()
        try{ShortVideoTranscode.export(source,output,options,size,clip)}catch(e:Throwable){
            reportExport(label,"error",started,cpu,output);throw e
        }
        reportExport(label,"exported",started,cpu,output)
    }
    internal fun fixture():ByteArray{
        // Original synthetic red 64x64, 10 fps, 0.5s, no audio.
        return android.util.Base64.decode("AAAAIGZ0eXBpc29tAAACAGlzb21pc28yYXZjMW1wNDEAAAN1bW9vdgAAAGxtdmhkAAAAAAAAAAAAAAAAAAAD6AAAAfQAAQAAAQAAAAAAAAAAAAAAAAEAAAAAAAAAAAAAAAAAAAABAAAAAAAAAAAAAAAAAABAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAgAAAqB0cmFrAAAAXHRraGQAAAADAAAAAAAAAAAAAAABAAAAAAAAAfQAAAAAAAAAAAAAAAAAAAAAAAEAAAAAAAAAAAAAAAAAAAABAAAAAAAAAAAAAAAAAABAAAAAAEAAAABAAAAAAAAkZWR0cwAAABxlbHN0AAAAAAAAAAEAAAH0AAAIAAABAAAAAAIYbWRpYQAAACBtZGhkAAAAAAAAAAAAAAAAAAAoAAAAFABVxAAAAAAALWhkbHIAAAAAAAAAAHZpZGUAAAAAAAAAAAAAAABWaWRlb0hhbmRsZXIAAAABw21pbmYAAAAUdm1oZAAAAAEAAAAAAAAAAAAAACRkaW5mAAAAHGRyZWYAAAAAAAAAAQAAAAx1cmwgAAAAAQAAAYNzdGJsAAAAv3N0c2QAAAAAAAAAAQAAAK9hdmMxAAAAAAAAAAEAAAAAAAAAAAAAAAAAAAAAAEAAQABIAAAASAAAAAAAAAABFUxhdmM2MS4xOS4xMDEgbGlieDI2NAAAAAAAAAAAAAAAGP//AAAANWF2Y0MBZAAK/+EAGGdkAAqs2UQmwEQAAAMABAAAAwBQPEiWWAEABmjr48siwP34+AAAAAAQcGFzcAAAAAEAAAABAAAAFGJ0cnQAAAAAAAAw8AAABdAAAAAYc3R0cwAAAAAAAAABAAAABQAABAAAAAAUc3RzcwAAAAAAAAABAAAAAQAAADhjdHRzAAAAAAAAAAUAAAABAAAIAAAAAAEAABQAAAAAAQAACAAAAAABAAAAAAAAAAEAAAQAAAAAHHN0c2MAAAAAAAAAAQAAAAEAAAAFAAAAAQAAAChzdHN6AAAAAAAAAAAAAAAFAAAAKwAAAA4AAAAMAAAADAAAAAwAAAAUc3RjbwAAAAAAAAABAAADpQAAAGF1ZHRhAAAAWW1ldGEAAAAAAAAAIWhkbHIAAAAAAAAAAG1kaXJhcHBsAAAAAAAAAAAAAAAALGlsc3QAAAAkqXRvbwAAABxkYXRhAAAAAQAAAABMYXZmNjEuNy4xMDMAAAAIZnJlZQAAAGVtZGF0AAAAJ2WIhAAQ//7mwPmWVQ1Xf/1pPSv4zSLlJeKSOrCiJeV3ezaG+F4beQAAAApBmiRsQ3/+p4+IAAAACEGeQniHfwW9AAAACAGeYXRDfwd8AAAACAGeY2pDfwd9",android.util.Base64.DEFAULT)
    }
    @Test fun libraryV2RealExportRoundTripPreservesAllBytes(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val library=WallpaperLibrary(context)
        val original=library.saveScript(null,"QA roundtrip",com.dpsmpx.dplauncher.core.WallpaperDsl.MATRIX_DATA_EXAMPLE)
        val clip=fixture()
        val video=VideoWallpaperStore.stage(context,clip.inputStream()).first
        val png=WallpaperQaFixtures.png()
        var imported:WallpaperLibraryArchive.Imported?=null
        try{
            assertTrue(library.renameVideo(video,"QA roundtrip video"))
            DslImageStore.save(context,3,png,original.id)
            val activeBefore=VideoWallpaperStore.selected(context)
            val scriptBefore=library.activeScript()
            val out=java.io.ByteArrayOutputStream()
            val archive=WallpaperLibraryArchive(context)
            archive.writeSelection(out,setOf(original.id),setOf(video))
            imported=archive.read(out.toByteArray().inputStream())
            val script=library.scripts().single{it.id==imported!!.scripts.single()}
            val copiedVideo=imported.videos.single()
            assertNotEquals(original.id,script.id);assertNotEquals(video,copiedVideo)
            assertEquals(original.name,script.name);assertEquals(original.source,script.source)
            assertArrayEquals(png,DslImageStore.bytes(context,3,script.id))
            assertNull(DslImageStore.bytes(context,1,script.id))
            assertArrayEquals(clip,VideoWallpaperStore.file(context,copiedVideo).readBytes())
            assertEquals("QA roundtrip video",library.videoName(copiedVideo))
            assertArrayEquals(clip,VideoWallpaperStore.file(context,video).readBytes())
            assertEquals(activeBefore,VideoWallpaperStore.selected(context));assertEquals(scriptBefore,library.activeScript())
        }finally{
            imported?.scripts?.forEach{library.deleteScript(it)}
            imported?.videos?.forEach{VideoWallpaperStore.delete(context,it);library.forgetVideo(it)}
            library.deleteScript(original.id);VideoWallpaperStore.delete(context,video);library.forgetVideo(video)
        }
    }

    @Test fun savedVideoThumbnailIsBoundedAndRed(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val id=VideoWallpaperStore.stage(context,fixture().inputStream()).first
        try{
            val bitmap=requireNotNull(WallpaperVideoThumbnails.decode(VideoWallpaperStore.file(context,id)))
            try{
                assertTrue(bitmap.width in 1..160&&bitmap.height in 1..120)
                val pixel=bitmap.getPixel(bitmap.width/2,bitmap.height/2)
                assertTrue(android.graphics.Color.red(pixel)>150)
                assertTrue(android.graphics.Color.green(pixel)<100&&android.graphics.Color.blue(pixel)<100)
            }finally{bitmap.recycle()}
        }finally{VideoWallpaperStore.delete(context,id)}
    }

    @Test fun libraryArchiveMergeAndRollback(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val library=WallpaperLibrary(context)
        val bytes=fixture()
        val id="a".repeat(32)
        fun archive(sizeDelta:Int=0,missing:Boolean=false):ByteArray{
            val out=java.io.ByteArrayOutputStream()
            java.util.zip.ZipOutputStream(out).use{zip->
                val root=org.json.JSONObject().put("type","dp-wallpaper-library").put("schema",1)
                    .put("scripts",org.json.JSONArray().put(org.json.JSONObject().put("name","QA archive").put("source",com.dpsmpx.dplauncher.core.WallpaperDsl.EXAMPLE)))
                    .put("videos",org.json.JSONArray().put(org.json.JSONObject().put("id",id).put("name","QA clip").put("size",bytes.size+sizeDelta)))
                zip.putNextEntry(java.util.zip.ZipEntry("manifest.json"));zip.write(root.toString().toByteArray());zip.closeEntry()
                if(!missing){
                    zip.putNextEntry(java.util.zip.ZipEntry("videos/$id.mp4"));zip.write(bytes);zip.closeEntry()
                }
            }
            return out.toByteArray()
        }
        val beforeScripts=library.scripts()
        val beforeVideos=library.videos().toSet()
        val importer=WallpaperLibraryArchive(context)
        for(invalid in listOf(archive(sizeDelta=1),archive(sizeDelta=-1),archive(missing=true))){
            assertTrue(runCatching{importer.read(invalid.inputStream())}.isFailure)
            assertEquals(beforeScripts,library.scripts())
            assertEquals(beforeVideos,library.videos().toSet())
            assertTrue(WallpaperLibrary.pendingVideoIds(context).isEmpty())
        }
        val result=importer.read(archive().inputStream())
        try{
            assertEquals(1,result.scripts.size);assertEquals(1,result.videos.size)
            assertEquals("QA archive",library.scripts().single{it.id==result.scripts.single()}.name)
            assertEquals("QA clip",library.videoName(result.videos.single()))
            assertArrayEquals(bytes,VideoWallpaperStore.file(context,result.videos.single()).readBytes())
            assertTrue(library.videos().containsAll(beforeVideos))
            assertTrue(library.scripts().containsAll(beforeScripts))
        }finally{
            result.scripts.forEach{library.deleteScript(it)}
            result.videos.forEach{VideoWallpaperStore.delete(context,it);library.forgetVideo(it)}
        }
    }

    @Test fun preparedVideosRemainListedIndependentlyOfSelection(){
        val context=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        val first=VideoWallpaperStore.stage(context,fixture().inputStream()).first
        val second=VideoWallpaperStore.stage(context,fixture().inputStream()).first
        try{
            val library=WallpaperLibrary(context)
            assertTrue(library.renameVideo(first,"QA first video"))
            assertEquals("QA first video",WallpaperLibrary(context).videoName(first))
            assertTrue(VideoWallpaperStore.saved(context).containsAll(listOf(first,second)))
            VideoWallpaperStore.delete(context,first)
            assertFalse(VideoWallpaperStore.saved(context).contains(first))
            assertTrue(VideoWallpaperStore.saved(context).contains(second))
        }finally{
            VideoWallpaperStore.delete(context,first);VideoWallpaperStore.delete(context,second)
            WallpaperLibrary(context).forgetVideo(first)
        }
    }

    @Test fun failedVideoSelectionRestoresEveryAffectedPreference(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val prefs=context.getSharedPreferences("video_selection_test",android.content.Context.MODE_PRIVATE)
        val old="a".repeat(32);val gif="b".repeat(32);val candidate="c".repeat(32)
        try{
            assertTrue(prefs.edit().clear().putString(VideoWallpaperStore.KEY,old)
                .putString(GifWallpaperStore.KEY,gif).putString("dpWallpaperSolid","#abcdef")
                .putBoolean("dpWallpaperInside",false).putString("unrelated","keep").commit())
            val before=prefs.all.toMap()
            var calls=0
            val result=VideoSelection.apply(prefs,candidate){editor->
                assertTrue(editor.commit())
                ++calls>1 // Simulate an uncertain write after in-memory settings changed.
            }
            assertEquals(VideoSelection.Result.ROLLED_BACK,result)
            assertEquals(before,prefs.all);assertEquals(2,calls)
            assertEquals(VideoSelection.Result.APPLIED,VideoSelection.apply(prefs,candidate))
            assertEquals(candidate,prefs.getString(VideoWallpaperStore.KEY,null))
            assertFalse(prefs.contains(GifWallpaperStore.KEY));assertFalse(prefs.contains("dpWallpaperSolid"))
            assertTrue(prefs.getBoolean("dpWallpaperInside",false))
            assertEquals("keep",prefs.getString("unrelated",null))
        }finally{prefs.edit().clear().commit()}
    }
    @Test fun failedRollbackIsReportedAsUncertain(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val prefs=context.getSharedPreferences("video_selection_test_uncertain",android.content.Context.MODE_PRIVATE)
        try{
            assertTrue(prefs.edit().clear().putBoolean("unrelated",true).commit())
            var calls=0
            val result=VideoSelection.apply(prefs,"d".repeat(32)){editor->editor.commit();calls++;false}
            assertEquals(VideoSelection.Result.UNCERTAIN,result);assertEquals(2,calls)
            assertTrue(prefs.getBoolean("unrelated",false))
            assertFalse(prefs.contains("dpWallpaperInside"))
        }finally{prefs.edit().clear().commit()}
    }
    @Test fun realTranscodeTrimsUpscalesAndProducesValidatedAvc(){
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val context=instrumentation.targetContext
        val directory=java.io.File(context.cacheDir,"video-smoke-"+java.util.UUID.randomUUID())
        assertTrue(directory.mkdirs())
        val source=java.io.File(directory,"source.mp4")
        val output=java.io.File(directory,"converted.mp4")
        val bytes=fixture();source.writeBytes(bytes)
        val options=VideoConversionOptions(fps=10,bitrateKbps=500)
        val clip=VideoClip(100,400)
        val size=128 to 192
        val done=java.util.concurrent.CountDownLatch(1)
        val failure=java.util.concurrent.atomic.AtomicReference<Throwable?>()
        var transformer:Transformer?=null
        var staged:String?=null
        try{
            androidx.media3.effect.DebugTraceUtil.enableTracing=true
            val primaryStarted=android.os.SystemClock.elapsedRealtimeNanos()
            val primaryCpu=android.os.Process.getElapsedCpuTime()
            instrumentation.runOnMainSync{
                try{
                    transformer=VideoTranscode.create(context,options,object:Transformer.Listener{
                        override fun onCompleted(composition:Composition,exportResult:ExportResult){done.countDown()}
                        override fun onError(composition:Composition,exportResult:ExportResult,exportException:ExportException){
                            failure.set(exportException);done.countDown()
                        }
                    },software=true)
                    transformer!!.start(VideoTranscode.item(source,options,size,clip),output.absolutePath)
                }catch(e:Exception){failure.set(e);done.countDown()}
            }
            val completed=done.await(60,java.util.concurrent.TimeUnit.SECONDS)
            reportExport("media3_trim",if(!completed)"timeout" else if(failure.get()!=null)"error" else "exported",primaryStarted,primaryCpu,output)
            assertTrue("Media3 export timeout",completed)
            failure.get()?.let{
                // The user-visible contract is successful conversion through either production path.
                android.util.Log.w("DPLauncher","Surface export failed, exercising real CPU fallback",it)
                instrumentation.runOnMainSync{transformer?.cancel();transformer=null}
                measuredFallback("platform_trim_retry",source,output,options,size,clip)
            }
            val info=VideoOutputVerifier.verify(output,size,clip,options)
            android.util.Log.i(metricsTag,"DP_VIDEO_VERIFIED scenario=trim path=${if(failure.get()==null)"media3" else "platform"} samples=${info.samples} duration_us=${info.durationUs}")
            assertTrue("Trim did not shorten video",info.durationUs<500_000L)
            assertTrue(info.samples in 1..5)
            val media=android.media.MediaMetadataRetriever()
            try{
                media.setDataSource(output.absolutePath)
                val bitmap=media.getFrameAtTime(0,android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: error("No decoded output frame")
                try{
                    val pixel=bitmap.getPixel(bitmap.width/2,bitmap.height/2)
                    assertTrue(android.graphics.Color.red(pixel)>150)
                    assertTrue(android.graphics.Color.green(pixel)<100&&android.graphics.Color.blue(pixel)<100)
                }finally{bitmap.recycle()}
            }finally{media.release()}
            val result=output.inputStream().use{VideoWallpaperStore.stage(context,it)}
            staged=result.first
            assertEquals(info,result.second)
            assertArrayEquals(bytes,source.readBytes())
        }finally{
            instrumentation.runOnMainSync{transformer?.cancel()}
            androidx.media3.effect.DebugTraceUtil.enableTracing=false
            staged?.let{VideoWallpaperStore.delete(context,it)}
            directory.deleteRecursively()
        }
    }
    @Test fun shortCpuFallbackProducesActualVideoAndKeepsSource(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val dir=java.io.File(context.cacheDir,"video-cpu-"+java.util.UUID.randomUUID())
        assertTrue(dir.mkdirs())
        val source=java.io.File(dir,"source.mp4");val output=java.io.File(dir,"out.mp4")
        val bytes=fixture();source.writeBytes(bytes)
        try{
            val options=VideoConversionOptions(fps=10,bitrateKbps=500,crop=false)
            val clip=VideoClip(100,400)
            val size=128 to 192
            measuredFallback("platform_fit",source,output,options,size,clip)
            val info=VideoOutputVerifier.verify(output,size,clip,options)
            android.util.Log.i(metricsTag,"DP_VIDEO_VERIFIED scenario=fit path=platform samples=${info.samples} duration_us=${info.durationUs}")
            assertTrue(info.samples in 2..3)
            assertTrue(info.durationUs in 200_000L..400_000L)
            val meta=android.media.MediaMetadataRetriever()
            try{
                meta.setDataSource(output.absolutePath)
                val frame=meta.getFrameAtTime(0,android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: error("No fallback output frame")
                try{
                    val center=frame.getPixel(frame.width/2,frame.height/2)
                    assertTrue(android.graphics.Color.red(center)>150)
                    assertTrue(android.graphics.Color.green(center)<100)
                    val edge=frame.getPixel(frame.width/2,2)
                    assertTrue(android.graphics.Color.red(edge)<40&&android.graphics.Color.green(edge)<40&&android.graphics.Color.blue(edge)<40)
                }finally{frame.recycle()}
            }finally{meta.release()}
            assertArrayEquals(bytes,source.readBytes())
        }finally{dir.deleteRecursively()}
    }
    @Test fun minuteAvcSourceCanBeStagedAndConverted(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val dir=java.io.File(context.cacheDir,"video-minute-"+java.util.UUID.randomUUID())
        assertTrue(dir.mkdirs())
        val fixtureFile=java.io.File(dir,"fixture.mp4").apply{writeBytes(fixture())}
        val source=java.io.File(dir,"minute.mp4")
        val output=java.io.File(dir,"converted.mp4")
        var staged:String?=null
        try{
            // Repeat a genuine independently decodable AVC sync sample, with a new PTS each time.
            // No huge bitmap list and no mock MediaCodec; both native muxer and decoder run.
            val extractor=android.media.MediaExtractor()
            try{
                extractor.setDataSource(fixtureFile.absolutePath)
                val format=extractor.getTrackFormat(0)
                extractor.selectTrack(0)
                extractor.seekTo(0,android.media.MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                assertTrue(extractor.sampleFlags and android.media.MediaExtractor.SAMPLE_FLAG_SYNC!=0)
                val buffer=java.nio.ByteBuffer.allocate(65536)
                val n=extractor.readSampleData(buffer,0)
                assertTrue(n>0)
                val mux=android.media.MediaMuxer(source.absolutePath,android.media.MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                try{
                    val track=mux.addTrack(format);mux.start()
                    val info=android.media.MediaCodec.BufferInfo()
                    repeat(600){index->
                        buffer.position(0);buffer.limit(n)
                        info.set(0,n,index*100_000L,android.media.MediaCodec.BUFFER_FLAG_KEY_FRAME)
                        mux.writeSampleData(track,buffer,info)
                    }
                    info.set(0,0,60_000_000L,android.media.MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    mux.writeSampleData(track,java.nio.ByteBuffer.allocate(0),info)
                    mux.stop()
                }finally{mux.release()}
            }finally{extractor.release()}
            val before=source.readBytes()
            val original=source.inputStream().use{VideoWallpaperStore.stage(context,it)}
            staged=original.first
            assertEquals(600,original.second.samples)
            assertTrue(original.second.durationUs in 59_750_000L..60_250_000L)
            val options=VideoConversionOptions(fps=10,bitrateKbps=500)
            val clip=VideoClip(0,60_000)
            val size=64 to 64
            measuredFallback("platform_minute",source,output,options,size,clip)
            val converted=VideoOutputVerifier.verify(output,size,clip,options)
            android.util.Log.i(metricsTag,"DP_VIDEO_VERIFIED scenario=minute path=platform samples=${converted.samples} duration_us=${converted.durationUs}")
            assertEquals(600,converted.samples)
            assertTrue(converted.durationUs in 59_750_000L..60_250_000L)
            assertArrayEquals(before,source.readBytes())
        }finally{
            staged?.let{VideoWallpaperStore.delete(context,it)}
            dir.deleteRecursively()
        }
    }
    @Test fun sequentialDecoderReadsNonSyncFramesFromOriginalFixture(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val source=java.io.File.createTempFile("video-sequential-",".mp4",context.cacheDir)
        try{
            source.writeBytes(fixture())
            // The MP4 has a non-zero edit-list media time and B frames. Older
            // Android extractors can expose media timestamps rather than the
            // edited timeline. The decoder contract uses extractor PTS, just
            // like ShortVideoTranscode; do not assume a zero-based timeline.
            val extractor=android.media.MediaExtractor()
            val sync=ArrayList<Long>()
            val nonSync=ArrayList<Long>()
            try{
                extractor.setDataSource(source.absolutePath)
                val track=(0 until extractor.trackCount).first{
                    extractor.getTrackFormat(it).getString(android.media.MediaFormat.KEY_MIME)?.startsWith("video/")==true
                }
                extractor.selectTrack(track)
                while(extractor.sampleTrackIndex>=0){
                    val pts=extractor.sampleTime
                    assertTrue(pts>=0)
                    if(extractor.sampleFlags and android.media.MediaExtractor.SAMPLE_FLAG_SYNC!=0)sync.add(pts)
                    else nonSync.add(pts)
                    if(!extractor.advance())break
                }
            }finally{extractor.release()}
            assertEquals("Fixture must have exactly one sync frame",1,sync.size)
            val requested=nonSync.sorted()
            assertEquals("All four distinct non-sync frames must be present",
                listOf(100_000L,200_000L,300_000L,400_000L),requested.map{it-sync.single()})
            android.util.Log.i("DPLauncher","Sequential fixture sync=$sync nonSync=$requested")
            SequentialVideoFrames(source,requested.first(),android.os.SystemClock.elapsedRealtime()+30_000L).use{reader->
                for(pts in requested){
                    val bitmap=reader.frame(pts)
                    try{
                        assertEquals(64,bitmap.width);assertEquals(64,bitmap.height)
                        val pixel=bitmap.getPixel(32,32)
                        assertTrue(android.graphics.Color.red(pixel)>150)
                        assertTrue(android.graphics.Color.green(pixel)<100&&android.graphics.Color.blue(pixel)<100)
                    }finally{bitmap.recycle()}
                }
            }
            assertArrayEquals(fixture(),source.readBytes())
        }finally{source.delete()}
    }
    @Test fun sharedVerifierRejectsWrongGeometryAndBrokenContainer(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val source=java.io.File.createTempFile("video-verify-",".mp4",context.cacheDir)
        try{
            source.writeBytes(fixture())
            val options=VideoConversionOptions(fps=10,bitrateKbps=500)
            val clip=VideoClip(0,500)
            assertEquals(5,VideoOutputVerifier.verify(source,64 to 64,clip,options).samples)
            assertThrows(IllegalArgumentException::class.java){
                VideoOutputVerifier.verify(source,64 to 128,clip,options)
            }
            assertThrows(IllegalArgumentException::class.java){
                VideoOutputVerifier.verify(source,63 to 64,clip,options)
            }
            source.writeBytes(ByteArray(32))
            assertTrue(runCatching{VideoOutputVerifier.verify(source,64 to 64,clip,options)}.isFailure)
        }finally{source.delete()}
    }
    @Test fun nativeExtractorValidatesLocalAvc(){
        val bytes=fixture()
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val (id,info)=VideoWallpaperStore.stage(context,bytes.inputStream())
        try{
            assertEquals(64,info.width);assertEquals(64,info.height);assertEquals(5,info.samples)
            assertTrue(info.durationUs in 400000L..600000L)
            assertEquals(info,VideoWallpaperStore.inspect(VideoWallpaperStore.file(context,id)))
        }finally{VideoWallpaperStore.delete(context,id)}
        assertTrue(runCatching{VideoWallpaperStore.stage(context,ByteArray(32).inputStream())}.isFailure)
    }
    @Test fun systemPlayerProducesFrameOnSurfaceTexture(){
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val context=instrumentation.targetContext
        val (id,_)=VideoWallpaperStore.stage(context,fixture().inputStream())
        val received=java.util.concurrent.CountDownLatch(1)
        val rendered=java.util.concurrent.CountDownLatch(1)
        val failed=java.util.concurrent.atomic.AtomicBoolean(false)
        lateinit var texture:android.graphics.SurfaceTexture
        lateinit var surface:android.view.Surface
        lateinit var player:SystemVideoPlayer
        try{
            instrumentation.runOnMainSync{
                texture=android.graphics.SurfaceTexture(false)
                texture.setDefaultBufferSize(64,64)
                texture.setOnFrameAvailableListener({received.countDown()},android.os.Handler(android.os.Looper.getMainLooper()))
                surface=android.view.Surface(texture)
                player=SystemVideoPlayer({true},rendered={rendered.countDown()},failure={failed.set(true);rendered.countDown()})
                player.start(VideoWallpaperStore.file(context,id),surface)
            }
            assertTrue("No video rendering callback",rendered.await(12,java.util.concurrent.TimeUnit.SECONDS))
            assertFalse("Decoder failed",failed.get())
            assertTrue("No video buffer",received.await(3,java.util.concurrent.TimeUnit.SECONDS))
        }finally{
            instrumentation.runOnMainSync{
                player.stop();surface.release();texture.release()
            }
            VideoWallpaperStore.delete(context,id)
        }
    }
    @Test fun fallbackPostsOpaqueColorAndReleasesProducer(){
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val reader=android.media.ImageReader.newInstance(16,16,android.graphics.PixelFormat.RGBA_8888,2)
        val latch=java.util.concurrent.CountDownLatch(1)
        val thread=android.os.HandlerThread("fallback-test").apply{start()}
        try{
            reader.setOnImageAvailableListener({latch.countDown()},android.os.Handler(thread.looper))
            instrumentation.runOnMainSync{
                assertTrue(VideoFallback.draw(reader.surface,0xff204080.toInt()))
                assertTrue(reader.surface.isValid)
            }
            assertTrue("No static frame",latch.await(5,java.util.concurrent.TimeUnit.SECONDS))
            val image=reader.acquireLatestImage() ?: error("No image")
            image.use{
                val buffer=it.planes[0].buffer
                assertTrue(kotlin.math.abs(32-(buffer.get(0).toInt() and 255))<=2)
                assertTrue(kotlin.math.abs(64-(buffer.get(1).toInt() and 255))<=2)
                assertTrue(kotlin.math.abs(128-(buffer.get(2).toInt() and 255))<=2)
                assertEquals(255,buffer.get(3).toInt() and 255)
            }
            instrumentation.runOnMainSync{
                assertTrue(VideoFallback.draw(reader.surface,0xff000000.toInt()))
            }
        }finally{reader.close();thread.quitSafely()}
    }
    @Test fun systemPlayerReleasesBorrowedSurfaceAndRejectsIneligibleStart(){
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val context=instrumentation.targetContext
        val (id,_)=VideoWallpaperStore.stage(context,fixture().inputStream())
        try{
            instrumentation.runOnMainSync{
                val texture=android.graphics.SurfaceTexture(false)
                val surface=android.view.Surface(texture)
                var allowed=false
                var failures=0
                val player=SystemVideoPlayer({allowed},failure={failures++})
                try{
                    player.start(VideoWallpaperStore.file(context,id),surface)
                    assertFalse(player.active);assertEquals(1,failures)
                    allowed=true
                    player.start(VideoWallpaperStore.file(context,id),surface)
                    assertTrue(player.active)
                    player.stop();player.stop()
                    assertFalse(player.active)
                    assertTrue(surface.isValid)
                }finally{player.stop();surface.release();texture.release()}
            }
        }finally{VideoWallpaperStore.delete(context,id)}
    }
}
