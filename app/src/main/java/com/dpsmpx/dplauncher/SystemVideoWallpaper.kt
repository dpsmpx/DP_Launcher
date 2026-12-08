// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.service.wallpaper.WallpaperService
import android.view.Surface
import android.view.SurfaceHolder
import com.dpsmpx.dplauncher.core.VideoPolicy
import java.io.File

/**
 * Video-only producer. Never call lockCanvas on the wallpaper Surface.
 * The Surface belongs to WallpaperService; only MediaPlayer is released here.
 * All player operations and callbacks are confined to the main looper.
 */
internal class SystemVideoPlayer(
    private val eligible:()->Boolean,
    private val rendered:()->Unit={},
    private val failure:()->Unit={}
){
    private val handler=Handler(Looper.getMainLooper())
    private var player:MediaPlayer?=null
    private var timeout:Runnable?=null
    val active get()=player!=null

    fun start(file:File,surface:Surface){
        stop()
        if(!eligible()||!surface.isValid||!file.isFile){failure();return}
        try{
            val mp=MediaPlayer()
            player=mp
            mp.setDataSource(file.absolutePath)
            mp.setSurface(surface)
            mp.setOnPreparedListener{current->
                if(current!==player)return@setOnPreparedListener
                if(!eligible()){stop();return@setOnPreparedListener}
                try{
                    current.isLooping=true
                    current.setVolume(0f,0f)
                    current.setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING)
                    current.start()
                }catch(e:Exception){fail()}
            }
            mp.setOnInfoListener{current,what,_->
                if(current===player&&what==MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START){
                    if(!eligible())stop()
                    else{cancelTimeout();rendered()}
                }
                false
            }
            mp.setOnErrorListener{current,_,_->if(current===player)fail();true}
            val task=Runnable{if(player===mp)fail()}
            timeout=task;handler.postDelayed(task,8000)
            mp.prepareAsync()
        }catch(e:Exception){fail()}
    }
    private fun cancelTimeout(){timeout?.let{handler.removeCallbacks(it)};timeout=null}
    private fun fail(){stop();failure()}
    fun stop(){
        cancelTimeout()
        val old=player;player=null
        runCatching{old?.release()}
    }
}

class DpVideoWallpaperService:WallpaperService(){
    override fun onCreateEngine():Engine=VideoEngine()
    private inner class VideoEngine:Engine(){
        private val power=getSystemService(PowerManager::class.java)
        private var visible=false
        private var ready=false
        private var dead=false
        private var requested:String?=null
        private var failed:String?=null
        private var holderSurface:Surface?=null
        private var fallbackColor:Int?=null
        private val player=SystemVideoPlayer(::allowed,failure={failed=requested;showFallback()})
        private val signals=WallpaperSignals(this@DpVideoWallpaperService){refresh()}
        private fun allowed():Boolean{
            val config=DpWallpaperSettings.read(this@DpVideoWallpaperService)
            return !dead&&config.solidColor==null&&VideoPolicy.playing(visible,ready&&holderSurface?.isValid==true,power.isInteractive,
                power.isPowerSaveMode,config.still,config.speed)
        }
        private fun showFallback(){
            val surface=holderSurface ?: return
            if(dead||!visible||!ready||!power.isInteractive||!surface.isValid||player.active)return
            val config=DpWallpaperSettings.read(this@DpVideoWallpaperService)
            val color=VideoFallback.color(config,DpWallpaperSettings.scene(this@DpVideoWallpaperService))
            if(fallbackColor==color)return
            if(VideoFallback.draw(surface,color))fallbackColor=color
        }
        private fun refresh(){
            val id=VideoWallpaperStore.selected(this@DpVideoWallpaperService)
            val surface=holderSurface
            if(!allowed()||id==null||surface==null){
                player.stop();requested=null;failed=null;showFallback();return
            }
            if(requested==id&&player.active)return
            if(requested==id&&failed==id){showFallback();return}
            player.stop();requested=id;failed=null;fallbackColor=null
            player.start(VideoWallpaperStore.file(this@DpVideoWallpaperService,id),surface)
        }
        override fun onCreate(surfaceHolder:SurfaceHolder){
            super.onCreate(surfaceHolder);setTouchEventsEnabled(false);signals.start()
        }
        override fun onVisibilityChanged(visible:Boolean){this.visible=visible;if(!visible)fallbackColor=null;refresh()}
        override fun onSurfaceCreated(holder:SurfaceHolder){
            super.onSurfaceCreated(holder)
            player.stop();requested=null;failed=null;fallbackColor=null
            // Android follows onSurfaceCreated with onSurfaceChanged. Wait for
            // positive dimensions before allocating the decoder.
            holderSurface=holder.surface;ready=false
        }
        override fun onSurfaceChanged(holder:SurfaceHolder,format:Int,width:Int,height:Int){
            super.onSurfaceChanged(holder,format,width,height)
            // A Surface wrapper can be reused by Android with a different
            // native buffer queue. Always respect the authoritative change.
            player.stop();requested=null;failed=null;fallbackColor=null
            holderSurface=holder.surface;ready=width>0&&height>0&&holder.surface.isValid;refresh()
        }
        override fun onSurfaceDestroyed(holder:SurfaceHolder){
            ready=false;holderSurface=null;player.stop();requested=null;failed=null;fallbackColor=null
            super.onSurfaceDestroyed(holder)
        }
        override fun onDestroy(){
            dead=true;ready=false;visible=false;holderSurface=null
            signals.stop();player.stop();requested=null;failed=null;super.onDestroy()
        }
    }
}
