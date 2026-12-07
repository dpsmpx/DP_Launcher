// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.AtomicFile
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.concurrent.Executors

/** Fixed local slots, never an arbitrary path or URI supplied by DSL. */
internal object DslImageStore{
    const val REVISION="dpWallpaperImageRevision"
    const val MAX_BYTES=1024*1024
    const val MAX_SIDE=512
    fun file(context:Context,slot:Int):AtomicFile{
        require(slot in 1..4)
        return AtomicFile(File(context.filesDir,"wallpaper-image-$slot.bin"))
    }
    fun read(input:InputStream):ByteArray{
        val out=ByteArrayOutputStream()
        val buffer=ByteArray(8192)
        while(true){
            check(!Thread.currentThread().isInterrupted)
            val n=input.read(buffer);if(n<0)break
            require(n>0&&out.size()+n<=MAX_BYTES)
            out.write(buffer,0,n)
        }
        return out.toByteArray()
    }
    fun decode(bytes:ByteArray):Bitmap{
        require(bytes.size in 1..MAX_BYTES)
        val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
        BitmapFactory.decodeByteArray(bytes,0,bytes.size,bounds)
        require(bounds.outMimeType in listOf("image/png","image/jpeg"))
        require(bounds.outWidth in 1..MAX_SIDE&&bounds.outHeight in 1..MAX_SIDE)
        val options=BitmapFactory.Options().apply{inPreferredConfig=Bitmap.Config.ARGB_8888;inScaled=false}
        val bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.size,options) ?: error("Invalid image")
        if(bitmap.width!=bounds.outWidth||bitmap.height!=bounds.outHeight){bitmap.recycle();error("Image dimensions changed")}
        return bitmap
    }
    @Synchronized fun save(context:Context,slot:Int,bytes:ByteArray){
        decode(bytes).recycle()
        val target=file(context,slot);val out=target.startWrite()
        try{out.write(bytes);target.finishWrite(out)}
        catch(e:Exception){target.failWrite(out);throw e}
    }
    @Synchronized fun load(context:Context,slot:Int):Bitmap?=runCatching{
        val bytes=file(context,slot).openRead().use(::read)
        decode(bytes)
    }.getOrNull()
    @Synchronized fun remove(context:Context,slot:Int){file(context,slot).delete()}
    fun revision(context:Context)=DpWallpaperSettings.prefs(context).getString(REVISION,"").orEmpty()
    fun notifyChanged(context:Context){
        DpWallpaperSettings.prefs(context).edit().putString(REVISION,java.util.UUID.randomUUID().toString()).apply()
    }
}

/** Decode only referenced slots off the UI thread; drop stale results. */
internal class DslImagePlayback(private val context:Context,private val changed:()->Unit){
    private var key:Pair<Set<Int>,String>?=null
    private var generation=0L
    private var pending:java.util.concurrent.Future<*>?=null
    var images:Map<Int,Bitmap> = emptyMap()
        private set
    fun select(slots:Set<Int>){
        val next=if(slots.isEmpty())null else slots to DslImageStore.revision(context)
        if(key==next)return
        clear();key=next
        if(next==null)return
        val token=generation
        pending=worker.submit{
            val loaded=next.first.mapNotNull{slot->DslImageStore.load(context,slot)?.let{slot to it}}.toMap()
            main.post{
                if(token==generation){images=loaded;pending=null;changed()}
                else loaded.values.forEach{it.recycle()}
            }
        }
    }
    // Previously drawn hardware frames can hold the bitmap; release references, not recycle.
    fun clear(){generation++;pending?.cancel(true);pending=null;key=null;images=emptyMap()}
    companion object{
        private val worker=Executors.newSingleThreadExecutor()
        private val main=Handler(Looper.getMainLooper())
    }
}
