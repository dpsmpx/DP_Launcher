// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import com.dpsmpx.dplauncher.core.*
import org.json.JSONObject
import java.io.*
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import java.util.zip.ZipEntry

/** A separate explicit, unencrypted archive; ordinary workspace backup schema stays unchanged. */
internal class WallpaperMediaArchive(private val context:Context){
    private val prefs=DpWallpaperSettings.prefs(context)
    private val docs=BackupDocuments(context,WorkspaceStore(context))
    data class Staged(val settings:Map<String,Any>,val generation:String,val slots:Int,val gif:String?,val video:String?)
    companion object{
        val keys=setOf("dpWallpaperInside","dpWallpaperStill","dpWallpaperFps","dpWallpaperSpeed","dpWallpaperIntensity",
            "dpWallpaperPreset","dpWallpaperPalette","dpWallpaperDsl","dpWallpaperSolid")
        private val localKeys=setOf(GifWallpaperStore.KEY,VideoWallpaperStore.KEY,DslImageStore.GENERATION,DslImageStore.REVISION)
        const val MAX_ARCHIVE_BYTES=42L*1024*1024
        const val MAX_MANIFEST=64*1024
        private val names=setOf("manifest.json","wallpaper.gif","wallpaper.mp4","image1","image2","image3","image4")
        private fun limit(name:String)=when(name){
            "manifest.json"->MAX_MANIFEST
            "wallpaper.gif"->GifPolicy.MAX_BYTES
            "wallpaper.mp4"->VideoPolicy.MAX_BYTES
            else->DslImageStore.MAX_BYTES
        }
        private fun copy(input:InputStream,output:OutputStream,max:Int):Long{
            var total=0L;val buffer=ByteArray(32768)
            while(true){
                check(!Thread.currentThread().isInterrupted)
                val n=input.read(buffer);if(n<0)break
                require(n>0&&total+n<=max);output.write(buffer,0,n);total+=n
            }
            return total
        }
        private class Limited(input:InputStream):FilterInputStream(input){
            private var total=0L
            private fun count(n:Int):Int{if(n>0){total+=n;require(total<=MAX_ARCHIVE_BYTES)};return n}
            override fun read():Int{val n=super.read();if(n>=0)count(1);return n}
            override fun read(b:ByteArray,off:Int,len:Int)=count(super.read(b,off,len))
        }
    }
    private fun validatedSettings(raw:JSONObject):Map<String,Any>{
        require(raw.keys().asSequence().all{it in keys})
        val wrapper=JSONObject(docs.encodeSettings(Workspace(),emptyMap())).put("settings",raw)
        return docs.decode(wrapper.toString()).settings
    }
    fun export(uri:Uri){
        (context.contentResolver.openOutputStream(uri,"wt") ?: error("Cannot open archive")).use(::write)
    }
    fun write(output:OutputStream){
        val snapshot=prefs.all.filterKeys{it in keys}.filterValues{it!=null}.mapValues{it.value!!}
        val settings=JSONObject(snapshot);validatedSettings(settings)
        val gif=GifWallpaperStore.selected(context)
        val video=VideoWallpaperStore.selected(context)
        require(gif==null||video==null)
        require(!settings.has("dpWallpaperSolid")||(gif==null&&video==null))
        val generation=DslImageStore.generation(context)
        ZipOutputStream(BufferedOutputStream(output)).use{zip->
            fun entry(name:String,input:InputStream){
                input.use{
                    zip.putNextEntry(ZipEntry(name));copy(it,zip,limit(name));zip.closeEntry()
                }
            }
            val manifest=JSONObject().put("type","dp-wallpaper-media").put("schema",1).put("settings",settings)
            entry("manifest.json",manifest.toString().toByteArray(Charsets.UTF_8).inputStream())
            for(slot in 1..4)DslImageStore.bytes(context,slot,generation)?.let{entry("image$slot",it.inputStream())}
            if(gif!=null)entry("wallpaper.gif",GifWallpaperStore.read(context,gif).inputStream())
            if(video!=null)entry("wallpaper.mp4",VideoWallpaperStore.file(context,video).inputStream())
        }
    }
    fun stage(uri:Uri):Staged=(context.contentResolver.openInputStream(uri) ?: error("Cannot open archive")).use(::read)
    fun read(input:InputStream):Staged{
        val generation=DslImageStore.newGeneration()
        var gif:String?=null;var video:String?=null;var settings:Map<String,Any>?=null
        var slots=0;var total=0L
        val seen=hashSetOf<String>()
        try{
            ZipInputStream(BufferedInputStream(Limited(input))).use{zip->
                while(true){
                    val entry=zip.nextEntry ?: break
                    val name=entry.name
                    require(!entry.isDirectory&&name in names&&seen.add(name))
                    // Each entry is independently bounded; no untrusted path is opened.
                    if(name=="wallpaper.mp4"){
                        val pair=VideoWallpaperStore.stage(context,zip);video=pair.first
                        total+=VideoWallpaperStore.file(context,pair.first).length()
                    }else{
                        val out=ByteArrayOutputStream();total+=copy(zip,out,limit(name));val bytes=out.toByteArray()
                        when(name){
                            "manifest.json"->{
                                val root=JSONObject(String(bytes,Charsets.UTF_8))
                                require(root.getString("type")=="dp-wallpaper-media"&&root.getInt("schema")==1)
                                settings=validatedSettings(root.getJSONObject("settings"))
                            }
                            "wallpaper.gif"->{GifFrame.decode(bytes);gif=GifWallpaperStore.save(context,bytes)}
                            else->{DslImageStore.save(context,name.last().digitToInt(),bytes,generation);slots++}
                        }
                    }
                    require(total<=MAX_ARCHIVE_BYTES)
                    zip.closeEntry()
                }
            }
            val parsed=settings ?: error("Missing manifest")
            require(gif==null||video==null)
            require("dpWallpaperSolid" !in parsed||(gif==null&&video==null))
            return Staged(parsed,generation,slots,gif,video)
        }catch(e:Exception){
            DslImageStore.deleteGeneration(context,generation)
            gif?.let{GifWallpaperStore.delete(context,it)}
            video?.let{VideoWallpaperStore.delete(context,it)}
            throw e
        }
    }
    fun discard(staged:Staged){
        // Never delete a generation or media that became active, even after a failed commit.
        if(DslImageStore.generation(context)!=staged.generation)DslImageStore.deleteGeneration(context,staged.generation)
        staged.gif?.takeIf{it!=GifWallpaperStore.selected(context)}?.let{GifWallpaperStore.delete(context,it)}
        staged.video?.takeIf{it!=VideoWallpaperStore.selected(context)}?.let{VideoWallpaperStore.delete(context,it)}
    }
    fun apply(staged:Staged):Boolean{
        val oldGeneration=DslImageStore.generation(context)
        val oldGif=GifWallpaperStore.selected(context);val oldVideo=VideoWallpaperStore.selected(context)
        val previous=prefs.all.filterKeys{it in keys||it in localKeys}
        fun SharedPreferences.Editor.put(key:String,value:Any?){
            when(value){is Boolean->putBoolean(key,value);is Int->putInt(key,value);is String->putString(key,value);else->remove(key)}
        }
        val editor=prefs.edit()
        (keys+localKeys).forEach{editor.remove(it)}
        staged.settings.forEach{(key,value)->editor.put(key,value)}
        editor.putString(DslImageStore.GENERATION,staged.generation)
        editor.putString(DslImageStore.REVISION,staged.generation)
        staged.gif?.let{editor.putString(GifWallpaperStore.KEY,it)}
        staged.video?.let{editor.putString(VideoWallpaperStore.KEY,it)}
        if(!editor.commit()){
            val rollback=prefs.edit();(keys+localKeys).forEach{rollback.remove(it)}
            previous.forEach{(key,value)->rollback.put(key,value)}
            rollback.commit()
            return false
        }
        if(oldGeneration!=staged.generation)DslImageStore.deleteGeneration(context,oldGeneration)
        oldGif?.takeIf{it!=staged.gif}?.let{GifWallpaperStore.delete(context,it)}
        oldVideo?.takeIf{it!=staged.video}?.let{VideoWallpaperStore.delete(context,it)}
        return true
    }
}
