// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.util.AtomicFile
import java.io.File
import org.json.JSONObject

/**
 * Single archive transaction; journal records candidate IDs before writing any resource.
 * Recovery runs at process startup, before any activity or wallpaper engine opens media.
 * Never scan/delete arbitrary files. On uncertain commit, leave both versions until restart.
 */
internal class WallpaperImportJournal(private val context:Context){
    private val file=AtomicFile(File(context.filesDir,"wallpaper-import-pending.json"))
    private val idPattern=Regex("[0-9a-f]{32}")
    data class Previous(val generation:String?,val gif:String?,val video:String?)
    data class Entry(val candidate:String,val previous:Previous?=null)
    companion object{val LOCK=Any()}
    private fun valid(id:String)=id.also{require(idPattern.matches(it))}
    private fun nullableId(obj:JSONObject,key:String):String?=if(obj.isNull(key))null else valid(obj.getString(key))
    fun pending():Entry?{
        if(!file.baseFile.exists()&&!File(file.baseFile.path+".bak").exists())return null
        val bytes=file.openRead().use{
            val buf=ByteArray(4097);var size=0
            while(size<buf.size){val n=it.read(buf,size,buf.size-size);if(n<0)break;require(n>0);size+=n}
            require(size in 1..4096);buf.copyOf(size)
        }
        val obj=JSONObject(String(bytes,Charsets.UTF_8));require(obj.getInt("schema")==1)
        val candidate=valid(obj.getString("candidate"))
        val previous=if(obj.isNull("previous"))null else obj.getJSONObject("previous").let{
            Previous(nullableId(it,"generation"),nullableId(it,"gif"),nullableId(it,"video"))
        }
        require(previous==null||candidate!=previous.generation&&candidate!=previous.gif&&candidate!=previous.video)
        return Entry(candidate,previous)
    }
    private fun write(entry:Entry){
        valid(entry.candidate)
        val obj=JSONObject().put("schema",1).put("candidate",entry.candidate)
        entry.previous?.let{
            obj.put("previous",JSONObject().put("generation",it.generation ?: JSONObject.NULL)
                .put("gif",it.gif ?: JSONObject.NULL).put("video",it.video ?: JSONObject.NULL))
        }
        val bytes=obj.toString().toByteArray(Charsets.UTF_8);require(bytes.size<=4096)
        val out=file.startWrite()
        try{out.write(bytes);file.finishWrite(out)}
        catch(e:Exception){file.failWrite(out);throw e}
        check(pending()==entry)
    }
    fun begin(candidate:String){
        check(pending()==null){"Wallpaper import already pending; restart to recover"}
        write(Entry(candidate))
    }
    fun prepareCommit(candidate:String,previous:Previous){
        check(pending()==Entry(candidate))
        write(Entry(candidate,previous))
    }
    private fun clear(){file.delete();check(pending()==null)}
    private fun cleanup(entry:Entry){
        val activeGeneration=DslImageStore.generation(context)
        val activeGif=GifWallpaperStore.selected(context)
        val activeVideo=VideoWallpaperStore.selected(context)
        val candidate=entry.candidate
        // Every ID is validated; a candidate is never deleted if any active pointer refers to it.
        if(candidate!=activeGeneration)DslImageStore.deleteGeneration(context,candidate)
        if(candidate!=activeGif)GifWallpaperStore.delete(context,candidate)
        if(candidate!=activeVideo)VideoWallpaperStore.delete(context,candidate)
        // Old resources are eligible for cleanup ONLY if the candidate generation was activated.
        if(activeGeneration==candidate)entry.previous?.let{old->
            if(old.generation!=activeGeneration)DslImageStore.deleteGeneration(context,old.generation)
            old.gif?.takeIf{it!=activeGif}?.let{GifWallpaperStore.delete(context,it)}
            old.video?.takeIf{it!=activeVideo}?.let{VideoWallpaperStore.delete(context,it)}
        }
        // Verify absence before clearing log so failed file deletion can be retried.
        if(candidate!=activeGeneration)check(!DslImageStore.generationExists(context,candidate))
        if(candidate!=activeGif)check(!GifWallpaperStore.exists(context,candidate))
        if(candidate!=activeVideo)check(!VideoWallpaperStore.file(context,candidate).exists())
        if(activeGeneration==candidate)entry.previous?.let{old->
            if(old.generation!=activeGeneration)check(!DslImageStore.generationExists(context,old.generation))
            old.gif?.takeIf{it!=activeGif}?.let{check(!GifWallpaperStore.exists(context,it))}
            old.video?.takeIf{it!=activeVideo}?.let{check(!VideoWallpaperStore.file(context,it).exists())}
        }
        clear()
    }
    fun finish(candidate:String)=synchronized(LOCK){
        val entry=pending() ?: return@synchronized
        check(entry.candidate==candidate)
        cleanup(entry)
    }
    fun recover():Boolean=synchronized(LOCK){
        val entry=pending() ?: return@synchronized false
        cleanup(entry);true
    }
}
