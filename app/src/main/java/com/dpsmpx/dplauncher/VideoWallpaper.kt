// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaPlayer
import android.os.PowerManager
import android.view.Surface
import android.view.TextureView
import android.view.View
import com.dpsmpx.dplauncher.core.VideoPolicy
import com.dpsmpx.dplauncher.core.VideoCropState
import com.dpsmpx.dplauncher.core.WallpaperConfig
import java.io.File
import java.io.InputStream
import java.util.UUID

internal data class VideoInfo(val width:Int,val height:Int,val durationUs:Long,val samples:Int)
internal object VideoWallpaperStore{
    const val KEY="dpWallpaperVideo"
    private val idPattern=Regex("[0-9a-f]{32}")
    private fun directory(context:Context)=File(context.filesDir,"wallpaper-video")
    fun selected(context:Context):String?=runCatching{
        DpWallpaperSettings.prefs(context).getString(KEY,null)?.takeIf{idPattern.matches(it)}
    }.getOrNull()
    fun file(context:Context,id:String):File{
        require(idPattern.matches(id))
        return File(directory(context),"$id.mp4")
    }
    fun inspect(file:File):VideoInfo{
        require(file.isFile&&file.length() in 12L..VideoPolicy.MAX_BYTES.toLong())
        // Require an ISO base media file type box; codec is checked independently.
        val header=ByteArray(12)
        java.io.DataInputStream(file.inputStream()).use{it.readFully(header)}
        require(String(header,4,4,Charsets.US_ASCII)=="ftyp")
        val extractor=MediaExtractor()
        try{
            extractor.setDataSource(file.absolutePath)
            val tracks=(0 until extractor.trackCount).filter{
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/")==true
            }
            require(tracks.size==1)
            val index=tracks.single();val format=extractor.getTrackFormat(index)
            require(format.getString(MediaFormat.KEY_MIME)=="video/avc")
            val width=format.getInteger(MediaFormat.KEY_WIDTH)
            val height=format.getInteger(MediaFormat.KEY_HEIGHT)
            val duration=format.getLong(MediaFormat.KEY_DURATION)
            val fps=if(format.containsKey(MediaFormat.KEY_FRAME_RATE))runCatching{format.getInteger(MediaFormat.KEY_FRAME_RATE)}.getOrElse{format.getFloat(MediaFormat.KEY_FRAME_RATE).toInt()} else null
            VideoPolicy.validate(width,height,duration,fps,1)
            extractor.selectTrack(index)
            var samples=0
            while(extractor.sampleTrackIndex>=0){
                check(!Thread.currentThread().isInterrupted)
                samples++;require(samples<=VideoPolicy.MAX_SAMPLES)
                if(!extractor.advance())break
            }
            VideoPolicy.validate(width,height,duration,fps,samples)
            return VideoInfo(width,height,duration,samples)
        }finally{extractor.release()}
    }
    fun stage(context:Context,input:InputStream,id:String=UUID.randomUUID().toString().replace("-","")):Pair<String,VideoInfo>{
        val dir=directory(context);check(dir.isDirectory||dir.mkdirs())
        val target=file(context,id);check(!target.exists())
        try{
            target.outputStream().use{VideoPolicy.copy(input,it);it.fd.sync()}
            return id to inspect(target)
        }catch(e:Exception){target.delete();throw e}
    }
    /** Completed prepared videos, excluding an uncommitted archive candidate. */
    fun saved(context:Context):List<String>{
        val pending=WallpaperImportJournal(context).pending()?.candidate
        val active=selected(context)
        val libraryPending=WallpaperLibrary.pendingVideoIds(context)
        return directory(context).listFiles().orEmpty().filter{
            it.isFile&&it.extension=="mp4"&&idPattern.matches(it.nameWithoutExtension)&&
                (it.nameWithoutExtension!=pending||it.nameWithoutExtension==active)&&
                it.nameWithoutExtension !in libraryPending
        }.sortedByDescending{it.lastModified()}.map{it.nameWithoutExtension}
    }
    fun delete(context:Context,id:String){file(context,id).delete()}
    fun prune(context:Context,keep:String?){
        directory(context).listFiles()?.filter{it.extension=="mp4"&&idPattern.matches(it.nameWithoutExtension)&&it.nameWithoutExtension!=keep}?.forEach{it.delete()}
    }
}

/** Internal HOME/preview playback. All MediaPlayer state is owned by the UI thread. */
internal class VideoWallpaperView(
    context:Context,private val source:File,private val preview:Boolean=false,
    private val state:(Boolean)->Unit={}
):TextureView(context),TextureView.SurfaceTextureListener{
    private val power=context.getSystemService(PowerManager::class.java)
    private val signals=WallpaperSignals(context){refresh()}
    private var player:MediaPlayer?=null
    private var output:Surface?=null
    private var failed=false
    private var timeout:Runnable?=null
    private var videoW=0
    private var videoH=0
    private val cropState=VideoCropState()
    private val cropMatrix=Matrix()
    private var homeVisible=true
    private var prepared=false
    private var seeking=false
    private var playing=false
    private var resumeMs=0
    private var rendered=false
    // A retained TextureView frame is not proof that the new decoder rendered.
    private var currentFrame=false
    private val releaseHandler=android.os.Handler(android.os.Looper.getMainLooper())
    private var idleReleaseScheduled=false
    private val idleRelease=Runnable{
        idleReleaseScheduled=false
        if(!allowed())stop(remember=!preview,keepFrame=isAvailable)
    }
    internal val hasDecoder:Boolean get()=player!=null
    internal val hasCurrentFrame:Boolean get()=currentFrame
    internal var playerCreations=0
        private set
    internal fun setHomeVisible(visible:Boolean){
        if(homeVisible==visible)return
        homeVisible=visible
        refresh()
    }
    init{
        surfaceTextureListener=this
        isOpaque=true;alpha=0f
        isClickable=false;isFocusable=false
        importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    override fun onAttachedToWindow(){super.onAttachedToWindow();signals.start();refresh()}
    override fun onDetachedFromWindow(){signals.stop();stop(remember=!preview);super.onDetachedFromWindow()}
    override fun onWindowVisibilityChanged(visibility:Int){super.onWindowVisibilityChanged(visibility);if(isAttachedToWindow)refresh()}
    override fun onVisibilityAggregated(isVisible:Boolean){super.onVisibilityAggregated(isVisible);if(isAttachedToWindow)refresh()}
    override fun onSurfaceTextureAvailable(texture:SurfaceTexture,width:Int,height:Int){refresh()}
    override fun onSurfaceTextureSizeChanged(texture:SurfaceTexture,width:Int,height:Int){crop()}
    override fun onSurfaceTextureDestroyed(texture:SurfaceTexture):Boolean{stop(remember=!preview);failed=false;return true}
    override fun onSurfaceTextureUpdated(texture:SurfaceTexture){
        if(!currentFrame&&playing)player?.let{markFrame(it)}
    }
    private fun sameSource()=!preview&&VideoWallpaperStore.selected(context)?.let{VideoWallpaperStore.file(context,it)==source}==true
    private fun playbackAction(config:WallpaperConfig,sameSource:Boolean)=VideoPolicy.homeAction(
        homeVisible&&isAttachedToWindow&&isShown&&windowVisibility==VISIBLE,isAvailable,
        power.isInteractive,power.isPowerSaveMode,preview,sameSource,config.solidColor!=null,
        config.still,config.speed,prepared)
    // Decoder callbacks always recheck live eligibility. Within one refresh
    // use one settings/source snapshot rather than reading it twice.
    private fun allowed()=playbackAction(DpWallpaperSettings.read(context),sameSource())==VideoPolicy.HomeAction.PLAY
    private fun refresh(){
        val config=DpWallpaperSettings.read(context)
        val sameSource=sameSource()
        val action=playbackAction(config,sameSource)
        if(action!=VideoPolicy.HomeAction.PLAY){
            if(action==VideoPolicy.HomeAction.RETAIN_PAUSED){
                player?.let{mp->
                    if(playing)runCatching{mp.pause()}.onFailure{stop(remember=true,keepFrame=true)}
                }
                playing=false
                cancelTimeout()
                if(player!=null&&!idleReleaseScheduled){
                    idleReleaseScheduled=true
                    releaseHandler.postDelayed(idleRelease,8000)
                }
            }else stop(remember=!preview&&sameSource,keepFrame=!preview&&sameSource&&isAvailable)
            failed=false;return
        }
        cancelIdleRelease()
        if(failed)return
        player?.let{
            if(!prepared||seeking||!currentFrame)armTimeout(it)
            if(prepared&&!seeking&&!playing)startPrepared(it)
            return
        }
        val texture=surfaceTexture ?: return
        try{
            val mp=MediaPlayer()
            player=mp;currentFrame=false;playerCreations++
            val target=Surface(texture);output=target
            mp.setSurface(target);mp.setDataSource(source.absolutePath)
            mp.setOnVideoSizeChangedListener{current,w,h->
                if(current===player){videoW=w;videoH=h;crop()}
            }
            mp.setOnPreparedListener{current->
                if(current!==player)return@setOnPreparedListener
                prepared=true
                runCatching{
                    current.isLooping=true;current.setVolume(0f,0f)
                    if(resumeMs>0&&!preview){
                        seeking=true
                        current.seekTo(resumeMs.toLong().coerceAtMost((current.duration-1).coerceAtLeast(0).toLong()),MediaPlayer.SEEK_CLOSEST)
                    }else if(allowed())startPrepared(current) else refresh()
                }.onFailure{fail()}
            }
            mp.setOnSeekCompleteListener{current->
                if(current===player){seeking=false;if(allowed())startPrepared(current)else refresh()}
            }
            mp.setOnInfoListener{current,what,_->
                if(current===player&&what==MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START){
                    if(!allowed())refresh() else markFrame(current)
                }
                false
            }
            mp.setOnErrorListener{current,_,_->if(current===player)fail();true}
            armTimeout(mp)
            mp.prepareAsync()
        }catch(e:Exception){fail()}
    }
    private fun startPrepared(mp:MediaPlayer){
        if(mp!==player||playing||!prepared||seeking||!allowed())return
        runCatching{
            mp.start();playing=true
            if(!currentFrame)armTimeout(mp)
        }.onFailure{fail()}
    }
    private fun armTimeout(mp:MediaPlayer){
        if(timeout!=null)return
        val task=Runnable{if(player===mp)fail()}
        timeout=task;releaseHandler.postDelayed(task,8000)
    }
    private fun markFrame(mp:MediaPlayer){
        if(mp!==player||currentFrame||!playing||!allowed())return
        cancelTimeout();currentFrame=true;rendered=true;alpha=1f;state(true)
    }
    private fun crop(){
        val (sx,sy)=cropState.update(width,height,videoW,videoH) ?: return
        cropMatrix.setScale(sx,sy,width/2f,height/2f)
        setTransform(cropMatrix)
    }
    private fun cancelTimeout(){timeout?.let{releaseHandler.removeCallbacks(it)};timeout=null}
    private fun fail(){failed=true;val hadPlayer=player!=null;stop();if(!hadPlayer)state(false)}
    private fun cancelIdleRelease(){
        releaseHandler.removeCallbacks(idleRelease);idleReleaseScheduled=false
    }
    private fun stop(remember:Boolean=false,keepFrame:Boolean=false){
        cancelTimeout();cancelIdleRelease()
        val old=player
        if(remember&&prepared&&!seeking&&old!=null)runCatching{resumeMs=old.currentPosition.coerceAtLeast(0)}
        if(!remember)resumeMs=0
        if(!keepFrame||!rendered){alpha=0f;rendered=false}
        player=null;prepared=false;playing=false;seeking=false;currentFrame=false
        runCatching{old?.release()}
        val surface=output;output=null
        runCatching{surface?.release()}
        videoW=0;videoH=0;cropState.reset()
        if(old!=null)state(false)
    }
}
