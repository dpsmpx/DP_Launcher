// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import com.dpsmpx.dplauncher.core.*

class DpWallpaperService:WallpaperService(){
    override fun onCreateEngine():Engine=DpEngine()
    private inner class DpEngine:Engine(){
        private val handler=Handler(Looper.getMainLooper())
        private val renderer=DpWallpaperRenderer()
        private val liveData=WallpaperLiveData(this@DpWallpaperService)
        private val dataSignals=WallpaperDataSignals(this@DpWallpaperService){liveData.clear();requestFrame()}
        private val power=getSystemService(PowerManager::class.java)
        private var config=DpWallpaperSettings.read(this@DpWallpaperService)
        private var scene=DpWallpaperSettings.scene(this@DpWallpaperService)
        private var visible=false
        private var ready=false
        private var dead=false
        private var surfaceFailures=0
        private val frame=Runnable{drawFrame()}
        private val gif=GifPlayback(this@DpWallpaperService){refreshGif();requestFrame()}
        private val assets=DslImagePlayback(this@DpWallpaperService){requestFrame()}
        private fun active()=!dead&&WallpaperPolicy.resourcesActive(visible,ready,power.isInteractive)
        private fun suspendFrames(){
            handler.removeCallbacks(frame);surfaceFailures=0;dataSignals.stop();liveData.clear();renderer.releaseResources();assets.clear();gif.clear()
        }
        private fun refreshGif(){
            if(!active()){suspendFrames();return}
            val media=WallpaperPolicy.mediaActive(config,true,true,true)
            gif.select(if(media)GifWallpaperStore.selected(this@DpWallpaperService) else null)
            assets.select(if(WallpaperPolicy.sceneMediaActive(media,gif.loading,gif.frame!=null))scene?.imageSlots.orEmpty() else emptySet())
        }
        private val signals=WallpaperSignals(this@DpWallpaperService){
            liveData.clear();config=DpWallpaperSettings.read(this@DpWallpaperService);scene=DpWallpaperSettings.scene(this@DpWallpaperService);refreshGif();requestFrame()
        }
        override fun onCreate(surfaceHolder:SurfaceHolder){
            super.onCreate(surfaceHolder);setTouchEventsEnabled(false);signals.start()
        }
        override fun onVisibilityChanged(visible:Boolean){
            this.visible=visible
            refreshGif();requestFrame()
        }
        override fun onSurfaceCreated(holder:SurfaceHolder){super.onSurfaceCreated(holder);ready=true;refreshGif();requestFrame()}
        override fun onSurfaceChanged(holder:SurfaceHolder,format:Int,width:Int,height:Int){
            super.onSurfaceChanged(holder,format,width,height);ready=width>0&&height>0;refreshGif();requestFrame()
        }
        override fun onSurfaceDestroyed(holder:SurfaceHolder){
            ready=false;suspendFrames();super.onSurfaceDestroyed(holder)
        }
        override fun onDestroy(){
            dead=true;ready=false;visible=false;suspendFrames();signals.stop();super.onDestroy()
        }
        private fun requestFrame(){
            handler.removeCallbacks(frame);surfaceFailures=0
            if(active())handler.post(frame) else suspendFrames()
        }
        private fun drawFrame(){
            if(!active()){suspendFrames();return}
            if(!surfaceHolder.surface.isValid){retrySurface();return}
            val frameStarted=SystemClock.uptimeMillis()
            val movie=gif.frame
            val savePower=power.isPowerSaveMode
            val animate=WallpaperPolicy.renderAnimated(config,true,savePower,gif.loading,movie?.animated,scene?.animated)
            val sources=if(config.solidColor==null&&movie==null&&!gif.loading)scene?.dataSources.orEmpty() else emptySet()
            dataSignals.select(sources,false,true)
            val snapshot=liveData.read(sources,false)
            val success=runCatching{
                val canvas=surfaceHolder.lockCanvas() ?: return@runCatching false
                try{val elapsed=if(animate)SystemClock.elapsedRealtime() else 0L
                    if(movie!=null){renderer.releaseResources();movie.draw(canvas,config,elapsed)} else renderer.draw(canvas,config,elapsed,scene,assets.images,snapshot.values,snapshot.conditions)}
                finally{surfaceHolder.unlockCanvasAndPost(canvas)}
                true
            }.getOrDefault(false)
            if(!success){retrySurface();return}
            surfaceFailures=0
            if(active()){
                if(animate)handler.postDelayed(frame,WallpaperPolicy.nextFrameDelay(config,SystemClock.uptimeMillis()-frameStarted))
                else if(liveData.enabled(sources,false))handler.postDelayed(frame,WallpaperDataPolicy.refreshDelay(sources,false,savePower,System.currentTimeMillis()))
            }
        }
        private fun retrySurface(){
            if(!active()){suspendFrames();return}
            WallpaperPolicy.surfaceRetryDelay(++surfaceFailures)?.let{handler.postDelayed(frame,it)}
        }
    }
}
