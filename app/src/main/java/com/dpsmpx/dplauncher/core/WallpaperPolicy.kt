// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

enum class WallpaperPreset{MATRIX,AURORA,ORBITS,WAVES}
enum class WallpaperPalette{OCEAN,FOREST,DUSK,MONO}
data class WallpaperConfig(val preset:WallpaperPreset=WallpaperPreset.AURORA,val palette:WallpaperPalette=WallpaperPalette.OCEAN,
                           val fps:Int=15,val speed:Int=100,val intensity:Int=50,val still:Boolean=false,val solidColor:Int?=null){
    fun bounded()=copy(fps=fps.coerceIn(5,30),speed=speed.coerceIn(0,200),intensity=intensity.coerceIn(0,100))
}
object WallpaperPolicy{
    fun resourcesActive(visible:Boolean,surfaceReady:Boolean,interactive:Boolean)=
        visible&&surfaceReady&&interactive
    // Static GIFs and DSL images are still needed in visible still/power-save mode.
    fun mediaActive(config:WallpaperConfig,visible:Boolean,surfaceReady:Boolean,interactive:Boolean)=
        resourcesActive(visible,surfaceReady,interactive)&&config.solidColor==null
    fun animate(config:WallpaperConfig,visible:Boolean,surfaceReady:Boolean,interactive:Boolean,powerSave:Boolean)=
        mediaActive(config,visible,surfaceReady,interactive)&&!powerSave&&!config.still&&config.speed>0&&config.intensity>0
    fun frameDelay(config:WallpaperConfig)= (1000L+config.bounded().fps-1)/config.bounded().fps
    fun primitives(config:WallpaperConfig)= (config.bounded().intensity*24/100)
    fun phase(elapsedMs:Long,config:WallpaperConfig):Double{
        if(config.still||config.speed<=0)return 0.0
        return (elapsedMs.coerceAtLeast(0)%360000L)*config.bounded().speed/100000.0
    }
}
