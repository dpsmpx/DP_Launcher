// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.graphics.Canvas
import android.os.PowerManager
import android.os.SystemClock
import android.view.View
import com.dpsmpx.dplauncher.core.*

internal class DpWallpaperView(context:Context,private val previewScene:WallpaperScene?=null,private val privateHome:Boolean=false,private val videoOverlay:Boolean=false,private val previewScriptId:String?=null,private val timing:FrameTiming?=null):View(context){
    private val renderer=DpWallpaperRenderer()
    private val liveData=WallpaperLiveData(context.applicationContext)
    private val dataSignals=WallpaperDataSignals(context.applicationContext){liveData.clear();invalidate()}
    private val nextFrame=Runnable{invalidate()}
    private val power=context.getSystemService(PowerManager::class.java)
    private fun readConfig()=DpWallpaperSettings.read(context).let{if(previewScene!=null||videoOverlay)it.copy(solidColor=null) else it}
    private val gif=GifPlayback(context.applicationContext){refreshGif();if(active())invalidate()}
    private val assets=DslImagePlayback(context.applicationContext,previewScriptId){invalidate()}
    private var config=readConfig()
    private var scene=previewScene ?: DpWallpaperSettings.scene(context)
    private var homeVisible=true
    internal fun setHomeVisible(visible:Boolean){
        if(homeVisible==visible)return
        homeVisible=visible
        if(visible){refreshGif();invalidate()}else suspendFrames()
    }
    private fun active()=WallpaperPolicy.resourcesActive(homeVisible&&isShown&&windowVisibility==VISIBLE,isAttachedToWindow,power.isInteractive)
    private fun suspendFrames(){
        timing?.pause();removeCallbacks(nextFrame);dataSignals.stop();liveData.clear();renderer.releaseResources();assets.clear();gif.clear()
    }
    private fun refreshGif(){
        if(!active()){suspendFrames();return}
        val media=WallpaperPolicy.mediaActive(config,true,true,true)
        gif.select(if(media&&previewScene==null&&!videoOverlay)GifWallpaperStore.selected(context) else null)
        assets.select(if(WallpaperPolicy.sceneMediaActive(media,gif.loading,gif.frame!=null))scene?.imageSlots.orEmpty() else emptySet())
    }
    private val signals=WallpaperSignals(context){
        timing?.pause();liveData.clear();config=readConfig();scene=previewScene ?: DpWallpaperSettings.scene(context)
        refreshGif();if(active())invalidate()
    }
    init{importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_NO;isClickable=false;isFocusable=false}
    override fun onAttachedToWindow(){super.onAttachedToWindow();signals.start();config=readConfig();scene=previewScene ?: DpWallpaperSettings.scene(context);refreshGif();invalidate()}
    override fun onDetachedFromWindow(){suspendFrames();signals.stop();super.onDetachedFromWindow()}
    override fun onWindowVisibilityChanged(visibility:Int){super.onWindowVisibilityChanged(visibility);if(visibility==VISIBLE){refreshGif();if(active())invalidate()}else suspendFrames()}
    override fun onVisibilityAggregated(isVisible:Boolean){super.onVisibilityAggregated(isVisible);if(isVisible){refreshGif();if(active())invalidate()}else suspendFrames()}
    override fun onWindowFocusChanged(hasWindowFocus:Boolean){super.onWindowFocusChanged(hasWindowFocus);liveData.clear();invalidate()}
    override fun onDraw(canvas:Canvas){
        super.onDraw(canvas)
        removeCallbacks(nextFrame)
        val shown=active()
        if(!shown){suspendFrames();return}
        val frameStarted=SystemClock.uptimeMillis()
        val movie=gif.frame
        val savePower=power.isPowerSaveMode
        val animate=(!videoOverlay||scene!=null)&&WallpaperPolicy.renderAnimated(config,shown,savePower,gif.loading,movie?.animated,scene?.animated)
        val elapsed=if(animate)SystemClock.elapsedRealtime() else 0L
        val privateVisible=privateHome&&shown&&hasWindowFocus()
        val sources=if(config.solidColor==null&&movie==null&&shown&&!gif.loading)scene?.dataSources.orEmpty() else emptySet()
        dataSignals.select(sources,privateVisible,shown)
        val snapshot=liveData.read(sources,privateVisible)
        if(movie!=null){renderer.releaseResources();movie.draw(canvas,config,elapsed)} else renderer.draw(canvas,config,elapsed,scene,assets.images,snapshot.values,snapshot.conditions,videoOverlay)
        val workMs=SystemClock.uptimeMillis()-frameStarted
        timing?.record(frameStarted,workMs,animate)
        if(animate)postDelayed(nextFrame,WallpaperPolicy.nextFrameDelay(config,workMs))
        else if(shown&&liveData.enabled(sources,privateVisible))postDelayed(nextFrame,WallpaperDataPolicy.refreshDelay(sources,privateVisible,savePower,System.currentTimeMillis()))
    }
}
