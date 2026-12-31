// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

enum class WallpaperPreset(val script:String?=null){
    MATRIX,AURORA,ORBITS,WAVES,MATRIX_DATA(WallpaperDsl.MATRIX_DATA_EXAMPLE),ISOLINES(WallpaperDsl.ISOLINES_EXAMPLE);
    val scene by lazy { script?.let(WallpaperDsl::parse) }
}
enum class WallpaperPalette{OCEAN,FOREST,DUSK,MONO}
data class WallpaperConfig(val preset:WallpaperPreset=WallpaperPreset.AURORA,val palette:WallpaperPalette=WallpaperPalette.OCEAN,
                           val fps:Int=15,val speed:Int=100,val intensity:Int=50,val still:Boolean=false,val solidColor:Int?=null){
    fun bounded():WallpaperConfig =
        if(fps in 5..30&&speed in 0..200&&intensity in 0..100)this
        else copy(fps=fps.coerceIn(5,30),speed=speed.coerceIn(0,200),intensity=intensity.coerceIn(0,100))
}
object WallpaperPolicy{
    fun resourcesActive(visible:Boolean,surfaceReady:Boolean,interactive:Boolean)=
        visible&&surfaceReady&&interactive
    // Static GIFs and DSL images are still needed in visible still/power-save mode.
    fun mediaActive(config:WallpaperConfig,visible:Boolean,surfaceReady:Boolean,interactive:Boolean)=
        resourcesActive(visible,surfaceReady,interactive)&&config.solidColor==null
    fun animate(config:WallpaperConfig,visible:Boolean,surfaceReady:Boolean,interactive:Boolean,powerSave:Boolean)=
        mediaActive(config,visible,surfaceReady,interactive)&&!powerSave&&!config.still&&config.speed>0&&config.intensity>0
    fun frameDelay(config:WallpaperConfig):Long{
        val fps=config.fps.coerceIn(5,30)
        return (1000L+fps-1)/fps
    }
    /** Start-to-start cadence when affordable; back off rather than catch up after an overrun. */
    fun nextFrameDelay(config:WallpaperConfig,workMs:Long):Long{
        val period=frameDelay(config)
        val work=workMs.coerceAtLeast(0L)
        return if(work>=period)period else (period-work).coerceAtLeast(8L)
    }
    // GIF takes precedence over a DSL scene. During decoding keep a cheap
    // static fallback; only load scene bitmaps when GIF is absent or failed.
    fun sceneMediaActive(media:Boolean,gifLoading:Boolean,gifReady:Boolean)=media&&!gifLoading&&!gifReady
    fun renderAnimated(config:WallpaperConfig,active:Boolean,powerSave:Boolean,
        gifLoading:Boolean,gifAnimated:Boolean?,sceneAnimated:Boolean?):Boolean=
        !gifLoading&&animate(config,active,active,active,powerSave)&&(gifAnimated ?: (sceneAnimated!=false))
    // Bounded recovery after transient Surface lock failures; no busy loop.
    fun surfaceRetryDelay(failures:Int):Long?=when(failures){1->100L;2->250L;3->500L;else->null}
    /** Video filtering is deliberately independent of the legacy desktop tint. */
    fun tintColor(rgb:Int,percent:Int):Int=(percent.coerceIn(0,100)*255/100 shl 24) or (rgb and 0xffffff)
    fun primitives(config:WallpaperConfig)= (config.bounded().intensity*24/100)
    fun phase(elapsedMs:Long,config:WallpaperConfig):Double{
        if(config.still||config.speed<=0)return 0.0
        return (elapsedMs.coerceAtLeast(0)%360000L)*config.bounded().speed/100000.0
    }
}
