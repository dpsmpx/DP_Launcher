// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import android.view.View
import com.dpsmpx.dplauncher.core.*
import kotlin.math.*

internal object DpWallpaperSettings{
    fun prefs(context:Context)=context.getSharedPreferences("ui",Context.MODE_PRIVATE)
    fun read(context:Context):WallpaperConfig{
        val p=prefs(context)
        return runCatching{
            WallpaperConfig(
                runCatching{WallpaperPreset.valueOf(p.getString("dpWallpaperPreset","AURORA").orEmpty())}.getOrDefault(WallpaperPreset.AURORA),
                runCatching{WallpaperPalette.valueOf(p.getString("dpWallpaperPalette","OCEAN").orEmpty())}.getOrDefault(WallpaperPalette.OCEAN),
                p.getInt("dpWallpaperFps",15),p.getInt("dpWallpaperSpeed",100),p.getInt("dpWallpaperIntensity",50),p.getBoolean("dpWallpaperStill",false),solid(context)
            ).bounded()
        }.getOrDefault(WallpaperConfig())
    }
    fun solid(context:Context):Int?=runCatching{prefs(context).getString("dpWallpaperSolid",null)?.let(SolidWallpaper::parse)}.getOrNull()
    private val matrixData by lazy{WallpaperDsl.parse(WallpaperDsl.MATRIX_DATA_EXAMPLE)}
    fun scene(context:Context):WallpaperScene?=runCatching{
        prefs(context).getString("dpWallpaperDsl",null)?.let(WallpaperDsl::parse)
            ?: if(read(context).preset==WallpaperPreset.MATRIX_DATA)matrixData else null
    }.getOrNull()
    fun videoTint(context:Context):Int{
        val p=prefs(context)
        val rgb=when(p.getString("workspaceTint","SLATE")){
            "BLACK"->0x000000;"BLUE"->0x142C48;"GREEN"->0x15382C;else->0x202A34
        }
        return WallpaperPolicy.tintColor(rgb,p.getInt("dpWallpaperVideoTint",0))
    }
    fun relevant(key:String?)=key==null||key.startsWith("dpWallpaper")
}

/** Bounded Canvas primitives and predecoded local images; no per-frame decoding. */
internal class DpWallpaperRenderer{
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val imageRect=android.graphics.RectF()
    private val rain=MatrixRain()
    private val dataPaint=android.text.TextPaint(Paint.ANTI_ALIAS_FLAG).apply{typeface=android.graphics.Typeface.MONOSPACE}
    private var gradient:LinearGradient?=null
    private var oldWidth=0
    private var oldHeight=0
    private var oldPalette:WallpaperPalette?=null
    private var accent=0
    private var secondary=0
    private fun prepare(w:Int,h:Int,palette:WallpaperPalette){
        if(w==oldWidth&&h==oldHeight&&palette==oldPalette)return
        oldWidth=w;oldHeight=h;oldPalette=palette
        val colors=when(palette){
            WallpaperPalette.OCEAN->intArrayOf(0xff06182e.toInt(),0xff10405b.toInt(),0xff4edce2.toInt(),0xff648cf5.toInt())
            WallpaperPalette.FOREST->intArrayOf(0xff071b18.toInt(),0xff194739.toInt(),0xff86d9a1.toInt(),0xffd0db73.toInt())
            WallpaperPalette.DUSK->intArrayOf(0xff24162d.toInt(),0xff542941.toInt(),0xfff49e85.toInt(),0xffc190f4.toInt())
            WallpaperPalette.MONO->intArrayOf(0xff11151b.toInt(),0xff333c46.toInt(),0xffbccbd9.toInt(),0xffedf2fa.toInt())
        }
        accent=colors[2];secondary=colors[3]
        gradient=LinearGradient(0f,0f,w.toFloat(),h.toFloat(),colors[0],colors[1],Shader.TileMode.CLAMP)
    }
    private var sceneGradient:LinearGradient?=null
    private var sceneWidth=0
    private var sceneHeight=0
    private var sceneStart=0
    private var sceneEnd=0
    private fun clearPresetGradient(){
        gradient=null;oldWidth=0;oldHeight=0;oldPalette=null
    }
    private fun clearSceneGradient(){
        sceneGradient=null;sceneWidth=0;sceneHeight=0;sceneStart=0;sceneEnd=0
    }
    internal fun retainedMatrixCells()=rain.retainedCells()
    internal fun retainedGradients()=(if(gradient!=null)1 else 0)+(if(sceneGradient!=null)1 else 0)
    internal fun retainedFonts()=fonts.size
    fun releaseResources(){
        clearTextLayouts();rain.clear();clearPresetGradient();clearSceneGradient()
        paint.shader=null
        fonts.clear();dataPaint.typeface=android.graphics.Typeface.MONOSPACE
    }
    private fun drawScene(canvas:Canvas,scene:WallpaperScene,config:WallpaperConfig,elapsedMs:Long,images:Map<Int,android.graphics.Bitmap>,data:Map<SceneValueSource,List<String>>,conditions:Set<SceneCondition>,overlay:Boolean){
        val w=canvas.width;val h=canvas.height
        clearPresetGradient()
        if(scene.matrix||overlay)clearSceneGradient()
        if(!scene.matrix)rain.clear()
        if(!overlay&&!scene.matrix&&(sceneGradient==null||sceneWidth!=w||sceneHeight!=h||sceneStart!=scene.startColor||sceneEnd!=scene.endColor)){
            sceneWidth=w;sceneHeight=h;sceneStart=scene.startColor;sceneEnd=scene.endColor
            sceneGradient=LinearGradient(0f,0f,w.toFloat(),h.toFloat(),sceneStart,sceneEnd,Shader.TileMode.CLAMP)
        }
        if(scene.matrix)rain.draw(canvas,config,elapsedMs,scene.matrixGrid,overlay) else if(!overlay){
            paint.style=Paint.Style.FILL;paint.alpha=255;paint.shader=sceneGradient
            canvas.drawRect(0f,0f,w.toFloat(),h.toFloat(),paint)
            paint.shader=null
        }
        val seconds=if(config.still)0.0 else elapsedMs.coerceAtLeast(0)/1000.0*config.speed/100.0
        for(shape in scene.shapes){
            if(shape.condition!=null&&shape.condition !in conditions)continue
            val offset=if(shape.dx!=0f||shape.dy!=0f)shape.offset(seconds) else 0f
            val x=(shape.x+shape.dx*offset)*w
            val y=(shape.y+shape.dy*(if(shape.dy==0f||shape.yPhase==0.0)offset else shape.offsetY(seconds)))*h
            paint.color=shape.color
            paint.alpha=(paint.alpha*config.intensity/100).coerceIn(0,255)
            when(shape.shape){
                SceneShape.CIRCLE->canvas.drawCircle(x,y,shape.w*min(w,h),paint)
                SceneShape.ELLIPSE->canvas.drawOval(x-shape.w*w/2,y-shape.h*h/2,x+shape.w*w/2,y+shape.h*h/2,paint)
                SceneShape.IMAGE->{
                    val bitmap=images[shape.imageSlot]
                    if(bitmap!=null){
                        imageRect.set(x-shape.w*w/2,y-shape.h*h/2,x+shape.w*w/2,y+shape.h*h/2)
                        canvas.drawBitmap(bitmap,null,imageRect,paint)
                    }
                }
                SceneShape.RECT->canvas.drawRect(x-shape.w*w/2,y-shape.h*h/2,x+shape.w*w/2,y+shape.h*h/2,paint)
            }
        }
        paint.alpha=255
        drawValues(canvas,scene,data,conditions)
    }
    private val fonts=HashMap<String,android.graphics.Typeface>()
    private data class TextLine(val text:String,val left:Float,val baseline:Float)
    private data class TextLayout(val size:Float,val lines:List<TextLine>)
    private data class TextKey(val width:Int,val height:Int,val lines:List<String>,val charging:Boolean,val locale:java.util.Locale)
    private data class CachedText(val key:TextKey,val layout:TextLayout)
    // One entry per public field of the current scene; at most MAX_VALUES.
    // Notification text/count is never retained by the renderer.
    private val textLayouts=HashMap<SceneValue,CachedText>()
    private var layoutScene:WallpaperScene?=null
    internal var textLayoutBuilds=0L
        private set
    internal fun cachedTextLayouts()=textLayouts.size
    fun clearTextLayouts(){textLayouts.clear();layoutScene=null}
    private fun font(style:SceneTextStyle)=fonts.getOrPut(style.font+":"+style.weight){
        android.graphics.Typeface.create(when(style.font){"sans"->"sans-serif";"serif"->"serif";else->"monospace"},when(style.weight){
            "bold"->android.graphics.Typeface.BOLD;"italic"->android.graphics.Typeface.ITALIC;"bold_italic"->android.graphics.Typeface.BOLD_ITALIC;else->android.graphics.Typeface.NORMAL
        })
    }
    private fun buildText(value:SceneValue,lines:List<String>,conditions:Set<SceneCondition>,locale:java.util.Locale,width:Int,height:Int):TextLayout{
        textLayoutBuilds++
        val w=value.w*width;val h=value.h*height
        val rowH=h/value.rows;val style=value.style
        val formatted=lines.take(value.rows).mapIndexed{i,line->style.render(value.source,line,i,conditions,locale)}
        dataPaint.textSize=max(1f,style.size?.times(min(width,height)) ?: rowH*.72f)
        if(formatted.isEmpty())return TextLayout(dataPaint.textSize,emptyList())
        if(style.overflow=="shrink"){
            val widest=formatted.maxOf{dataPaint.measureText(it)}.coerceAtLeast(1f)
            val fm=dataPaint.fontMetrics
            val blockHeight=(fm.descent-fm.ascent)*(1+(formatted.size-1)*style.spacing)
            dataPaint.textSize=max(1f,dataPaint.textSize*min(1f,min(w/widest,h/blockHeight.coerceAtLeast(1f))))
        }
        val metrics=dataPaint.fontMetrics
        val ink=metrics.descent-metrics.ascent
        val stride=if(style.size==null)rowH*style.spacing else ink*style.spacing
        val block=ink+(formatted.size-1)*stride
        val offset=if(style.size==null&&style.valign=="center") (rowH-ink)/2 else when(style.valign){
            "top"->0f;"bottom"->h-block;else->(h-block)/2
        }
        return TextLayout(dataPaint.textSize,formatted.mapIndexed{i,formattedLine->
            val line=if(style.overflow=="ellipsis")android.text.TextUtils.ellipsize(formattedLine,dataPaint,w,android.text.TextUtils.TruncateAt.END).toString() else formattedLine
            val measured=dataPaint.measureText(line)
            val left=when(style.align){"center"->(w-measured)/2;"right"->w-measured;else->0f}
            TextLine(line,left,offset-metrics.ascent+i*stride)
        })
    }
    private fun drawValues(canvas:Canvas,scene:WallpaperScene,data:Map<SceneValueSource,List<String>>,conditions:Set<SceneCondition>){
        if(layoutScene!==scene){clearTextLayouts();layoutScene=scene}
        val locale=java.util.Locale.getDefault()
        val width=canvas.width;val height=canvas.height
        for(value in scene.values){
            val privateField=value.source==SceneValueSource.NOTIFICATIONS||value.source==SceneValueSource.NOTIFICATION_COUNT||
                value.condition?.source==SceneValueSource.NOTIFICATION_COUNT
            if(value.condition!=null&&value.condition !in conditions){textLayouts.remove(value);continue}
            val lines=if(value.source==SceneValueSource.TEXT)STATIC_TEXT else data[value.source]
            if(lines==null||lines.isEmpty()){textLayouts.remove(value);continue}
            dataPaint.color=value.color
            dataPaint.typeface=font(value.style)
            dataPaint.textAlign=Paint.Align.LEFT
            val layout=if(privateField){
                textLayouts.remove(value)
                buildText(value,lines,conditions,locale,width,height)
            }else{
                val charging=SceneCondition.CHARGING in conditions
                val cached=textLayouts[value]
                if(cached!=null&&cached.key.width==width&&cached.key.height==height&&cached.key.lines==lines&&cached.key.charging==charging&&cached.key.locale==locale)cached.layout
                else buildText(value,lines,conditions,locale,width,height).also{
                    if(textLayouts.size<WallpaperDsl.MAX_VALUES||value in textLayouts)
                        textLayouts[value]=CachedText(TextKey(width,height,lines.toList(),charging,locale),it)
                }
            }
            dataPaint.textSize=layout.size
            val x=value.x*width;val y=value.y*height
            canvas.save();canvas.clipRect(x,y,x+value.w*width,y+value.h*height)
            for(line in layout.lines)canvas.drawText(line.text,x+line.left,y+line.baseline,dataPaint)
            canvas.restore()
        }
    }
    private companion object{val STATIC_TEXT=listOf("")}
    fun draw(canvas:Canvas,config:WallpaperConfig,elapsedMs:Long,scene:WallpaperScene?=null,images:Map<Int,android.graphics.Bitmap> = emptyMap(),data:Map<SceneValueSource,List<String>> = emptyMap(),conditions:Set<SceneCondition> = emptySet(),overlay:Boolean=false){
        val w=canvas.width;val h=canvas.height
        if(w<=0||h<=0)return
        if(config.solidColor!=null&&!overlay){releaseResources();canvas.drawColor(config.solidColor);return}
        if(scene!=null){drawScene(canvas,scene,config.bounded(),elapsedMs,images,data,conditions,overlay);return}
        if(layoutScene!=null)clearTextLayouts()
        clearSceneGradient()
        if(overlay){releaseResources();return}
        if(config.preset==WallpaperPreset.MATRIX||config.preset==WallpaperPreset.MATRIX_DATA){
            clearPresetGradient();rain.draw(canvas,config.bounded(),elapsedMs);return
        }
        rain.clear()
        prepare(w,h,config.palette)
        paint.style=Paint.Style.FILL;paint.alpha=255;paint.shader=gradient
        canvas.drawRect(0f,0f,w.toFloat(),h.toFloat(),paint)
        paint.shader=null
        val n=WallpaperPolicy.primitives(config)
        if(n==0)return
        val t=WallpaperPolicy.phase(elapsedMs,config)
        val unit=min(w,h).toFloat()
        for(i in 0 until n){
            val p=i.toDouble()/n
            val wave=sin(p*PI*2+t)
            paint.color=if(i%2==0)accent else secondary
            paint.alpha=(18+config.intensity*0.55).toInt().coerceIn(0,90)
            when(config.preset){
                WallpaperPreset.MATRIX,WallpaperPreset.MATRIX_DATA->Unit
                WallpaperPreset.AURORA->{
                    val x=(w*(p*1.35-0.18+0.07*sin(t+p*7))).toFloat()
                    val y=(h*(0.43+0.2*wave)).toFloat()
                    canvas.drawOval(x-unit*0.12f,y-h*0.46f,x+unit*0.12f,y+h*0.46f,paint)
                }
                WallpaperPreset.ORBITS->{
                    val angle=p*PI*2+t*(0.15+(i%3)*0.07)
                    val radius=unit*(0.16+0.23*(i%4)/3.0)
                    val x=(w/2.0+cos(angle)*radius).toFloat()
                    val y=(h/2.0+sin(angle)*radius).toFloat()
                    canvas.drawCircle(x,y,unit*(0.018f+(i%5)*0.007f),paint)
                }
                WallpaperPreset.WAVES->{
                    val y=(h*(p+0.05*wave)).toFloat()
                    paint.strokeWidth=max(1f,unit*0.007f);paint.style=Paint.Style.STROKE
                    var px=0f;var py=y
                    for(j in 1..16){
                        val x=w*j/16f
                        val yy=y+(unit*0.045*sin(j*0.45+p*9+t)).toFloat()
                        canvas.drawLine(px,py,x,yy,paint);px=x;py=yy
                    }
                    paint.style=Paint.Style.FILL
                }
            }
        }
        paint.alpha=255
    }
}

internal class WallpaperSignals(private val context:Context,private val changed:()->Unit){
    private val prefs=DpWallpaperSettings.prefs(context)
    private val handler=Handler(Looper.getMainLooper())
    private var registered=false
    private val dispatch=Runnable{if(registered)changed()}
    private val listener=SharedPreferences.OnSharedPreferenceChangeListener{_,key->
        if(registered&&DpWallpaperSettings.relevant(key)){
            handler.removeCallbacks(dispatch);handler.post(dispatch)
        }
    }
    private val receiver=object:BroadcastReceiver(){
        override fun onReceive(context:Context,intent:Intent){
            // Screen-off/power changes stop media immediately rather than
            // waiting for an already queued preference refresh.
            handler.removeCallbacks(dispatch)
            if(registered)changed()
        }
    }
    fun start(){
        if(registered)return
        prefs.registerOnSharedPreferenceChangeListener(listener)
        val filter=IntentFilter().apply{addAction(Intent.ACTION_SCREEN_ON);addAction(Intent.ACTION_SCREEN_OFF);addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)}
        try{
            if(Build.VERSION.SDK_INT>=33)context.registerReceiver(receiver,filter,Context.RECEIVER_NOT_EXPORTED)
            else context.registerReceiver(receiver,filter)
            registered=true
        }catch(e:Exception){prefs.unregisterOnSharedPreferenceChangeListener(listener)}
    }
    fun stop(){
        if(!registered)return
        registered=false;handler.removeCallbacks(dispatch);prefs.unregisterOnSharedPreferenceChangeListener(listener)
        runCatching{context.unregisterReceiver(receiver)}
    }
}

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
