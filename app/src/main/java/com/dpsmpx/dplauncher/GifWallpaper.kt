// SPDX-License-Identifier: GPL-3.0-only
@file:Suppress("DEPRECATION")
package com.dpsmpx.dplauncher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Movie
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import com.dpsmpx.dplauncher.core.GifPolicy
import com.dpsmpx.dplauncher.core.GifInfo
import com.dpsmpx.dplauncher.core.WallpaperConfig
import java.io.File
import java.util.UUID

/** Explicitly imported local GIF only. No persisted external URI or media permission. */
internal object GifWallpaperStore{
    const val KEY="dpWallpaperGif"
    private val idPattern=Regex("[0-9a-f]{32}")
    private fun directory(context:Context)=File(context.filesDir,"wallpaper-gif")
    fun selected(context:Context):String?=runCatching{
        DpWallpaperSettings.prefs(context).getString(KEY,null)?.takeIf{idPattern.matches(it)}
    }.getOrNull()
    fun read(context:Context,id:String):ByteArray{
        require(idPattern.matches(id))
        return File(directory(context),"$id.gif").inputStream().use(GifPolicy::read)
    }
    @Synchronized fun save(context:Context,bytes:ByteArray,id:String=UUID.randomUUID().toString().replace("-","")):String{
        require(idPattern.matches(id))
        GifPolicy.inspect(bytes)
        val dir=directory(context);check(dir.isDirectory||dir.mkdirs())
        val target=File(dir,"$id.gif");check(!target.exists())
        try{
            target.outputStream().use{it.write(bytes);it.fd.sync()}
            return id
        }catch(e:Exception){target.delete();throw e}
    }
    fun exists(context:Context,id:String):Boolean{require(idPattern.matches(id));return File(directory(context),"$id.gif").exists()}
    @Synchronized fun delete(context:Context,id:String){require(idPattern.matches(id));File(directory(context),"$id.gif").delete()}
    @Synchronized fun prune(context:Context,keep:String?){
        directory(context).listFiles()?.filter{it.name.endsWith(".gif")&&idPattern.matches(it.name.removeSuffix(".gif"))&&it.name!="$keep.gif"}?.forEach{it.delete()}
    }
}
internal class GifFrame private constructor(private val movie:Movie,val info:GifInfo){
    private val bitmap=Bitmap.createBitmap(info.width,info.height,Bitmap.Config.ARGB_8888)
    private val buffer=Canvas(bitmap)
    private val paint=Paint(Paint.FILTER_BITMAP_FLAG)
    private val destination=RectF()
    private var lastTime=-1
    val animated=info.frames>1&&movie.duration()>0
    fun draw(canvas:Canvas,config:WallpaperConfig,elapsed:Long){
        val time=if(config.still)0 else GifPolicy.time(elapsed,movie.duration(),config.speed)
        if(lastTime!=time){
            movie.setTime(time);bitmap.eraseColor(Color.TRANSPARENT);movie.draw(buffer,0f,0f)
            lastTime=time
        }
        canvas.drawColor(Color.BLACK)
        val scale=maxOf(canvas.width.toFloat()/info.width,canvas.height.toFloat()/info.height)
        val w=info.width*scale;val h=info.height*scale
        val x=(canvas.width-w)/2;val y=(canvas.height-h)/2
        destination.set(x,y,x+w,y+h)
        canvas.drawBitmap(bitmap,null,destination,paint)
    }
    // Bitmap stays GC-owned: a hardware display list may still reference its last frame.
    companion object{
        fun decode(bytes:ByteArray):GifFrame{
            val info=GifPolicy.inspect(bytes)
            val movie=Movie.decodeByteArray(bytes,0,bytes.size) ?: error("Unsupported GIF")
            require(movie.width()==info.width&&movie.height()==info.height)
            require(movie.duration() in 0..120_000)
            require(info.frames==1||movie.duration()>0)
            return GifFrame(movie,info)
        }
    }
}
/** Decode away from main, discard stale results on change/detach. */
internal class GifPlayback(private val context:Context,private val changed:()->Unit){
    private var generation=0L
    private var requested:String?=null
    private var pending:java.util.concurrent.Future<*>?=null
    var frame:GifFrame?=null
        private set
    val loading:Boolean get()=pending!=null
    fun select(id:String?){
        if(requested==id)return
        clear();requested=id
        if(id==null)return
        val token=generation
        pending=worker.submit{
            val decoded=runCatching{
                check(!Thread.currentThread().isInterrupted)
                val bytes=GifWallpaperStore.read(context,id)
                check(!Thread.currentThread().isInterrupted)
                GifFrame.decode(bytes)
            }.getOrNull()
            if(!Thread.currentThread().isInterrupted)main.post{
                if(token==generation){frame=decoded;pending=null;changed()}
            }
        }
    }
    fun clear(){
        if(requested==null&&pending==null&&frame==null)return
        generation++;pending?.cancel(true);worker.purge();pending=null;requested=null;frame=null
    }
    companion object{
        private val worker=java.util.concurrent.ThreadPoolExecutor(1,1,0L,
            java.util.concurrent.TimeUnit.MILLISECONDS,java.util.concurrent.LinkedBlockingQueue<Runnable>())
        private val main=Handler(Looper.getMainLooper())
    }
}
