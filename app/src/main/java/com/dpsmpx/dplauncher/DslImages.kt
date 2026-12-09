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

/** Fixed local slots, never an arbitrary path or URI supplied by DSL. */
internal object DslImageStore{
    const val REVISION="dpWallpaperImageRevision"
    const val GENERATION="dpWallpaperImageGeneration"
    private val idPattern=Regex("[0-9a-f]{32}")
    fun generation(context:Context):String?=DpWallpaperSettings.prefs(context).getString(GENERATION,null)?.takeIf{idPattern.matches(it)}
    fun newGeneration()=java.util.UUID.randomUUID().toString().replace("-","")
    const val MAX_BYTES=1024*1024
    const val MAX_SIDE=512
    fun file(context:Context,slot:Int,generation:String?=generation(context)):AtomicFile{
        require(slot in 1..4)
        require(generation==null||idPattern.matches(generation))
        val name=if(generation==null)"wallpaper-image-$slot.bin" else "wallpaper-image-$generation-$slot.bin"
        return AtomicFile(File(context.filesDir,name))
    }
    fun generationExists(context:Context,generation:String?):Boolean=(1..4).any{slot->
        val base=file(context,slot,generation).baseFile
        base.exists()||File(base.path+".bak").exists()||File(base.path+".new").exists()
    }
    @Synchronized fun copyGeneration(context:Context,from:String?,to:String){
        require(from!=to&&idPattern.matches(to))
        for(slot in 1..4){
            val bytes=bytes(context,slot,from)
            if(bytes==null)file(context,slot,to).delete() else save(context,slot,bytes,to)
        }
    }
    @Synchronized fun deleteGeneration(context:Context,generation:String?){
        for(slot in 1..4)file(context,slot,generation).delete()
    }
    @Synchronized fun bytes(context:Context,slot:Int,generation:String?):ByteArray?{
        val source=file(context,slot,generation)
        if(!source.baseFile.exists()&&!File(source.baseFile.path+".bak").exists())return null
        return source.openRead().use(::read)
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
    @Synchronized fun save(context:Context,slot:Int,bytes:ByteArray,generation:String?=generation(context)){
        decode(bytes).recycle()
        val target=file(context,slot,generation);val out=target.startWrite()
        try{out.write(bytes);target.finishWrite(out)}
        catch(e:Exception){target.failWrite(out);throw e}
    }
    @Synchronized fun load(context:Context,slot:Int,generation:String?=generation(context)):Bitmap?=runCatching{
        val bytes=file(context,slot,generation).openRead().use(::read)
        decode(bytes)
    }.getOrNull()
    @Synchronized fun remove(context:Context,slot:Int,generation:String?=generation(context)){file(context,slot,generation).delete()}
    fun revision(context:Context)=generation(context).orEmpty()+":"+DpWallpaperSettings.prefs(context).getString(REVISION,"").orEmpty()
    fun notifyChanged(context:Context){
        DpWallpaperSettings.prefs(context).edit().putString(REVISION,java.util.UUID.randomUUID().toString()).apply()
    }
}

/** Decode only referenced slots off the UI thread; drop stale results. */
internal class DslImagePlayback(private val context:Context,private val previewScriptId:String?=null,private val changed:()->Unit){
    private val library=WallpaperLibrary(context)
    private var key:Pair<Set<Int>,String>?=null
    private var generation=0L
    private var pending:java.util.concurrent.Future<*>?=null
    var images:Map<Int,Bitmap> = emptyMap()
        private set
    fun select(slots:Set<Int>){
        val imageGeneration=if(slots.isEmpty())null else previewScriptId ?: library.imageGeneration()
        val next=if(slots.isEmpty())null else slots.toSet() to (imageGeneration.orEmpty()+":"+DslImageStore.revision(context))
        if(key==next)return
        clear();key=next
        if(next==null)return
        val token=generation
        pending=worker.submit{
            val loaded=linkedMapOf<Int,Bitmap>()
            for(slot in next.first){
                if(Thread.currentThread().isInterrupted)break
                DslImageStore.load(context,slot,imageGeneration)?.let{loaded[slot]=it}
            }
            if(Thread.currentThread().isInterrupted)loaded.values.forEach{it.recycle()}
            else main.post{
                if(token==generation){images=loaded;pending=null;changed()}
                else loaded.values.forEach{it.recycle()}
            }
        }
    }
    // Previously drawn hardware frames can hold the bitmap; release references, not recycle.
    fun clear(){
        if(key==null&&pending==null&&images.isEmpty())return
        generation++;pending?.cancel(true);worker.purge();pending=null;key=null;images=emptyMap()
    }
    companion object{
        private val worker=java.util.concurrent.ThreadPoolExecutor(1,1,0L,
            java.util.concurrent.TimeUnit.MILLISECONDS,java.util.concurrent.LinkedBlockingQueue<Runnable>())
        private val main=Handler(Looper.getMainLooper())
    }
}
