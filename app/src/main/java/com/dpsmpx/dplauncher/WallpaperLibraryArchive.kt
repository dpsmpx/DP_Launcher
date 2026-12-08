// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.net.Uri
import com.dpsmpx.dplauncher.core.VideoPolicy
import com.dpsmpx.dplauncher.core.WallpaperDsl
import org.json.JSONArray
import org.json.JSONObject
import java.io.*
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Merge-only archive of saved DPW sources and prepared MP4 files.
 * Active wallpaper configuration and shared DSL image slots use WallpaperMediaArchive. */
internal class WallpaperLibraryArchive(private val context:Context){
    companion object{
        const val MAX_VIDEOS=256
        const val MAX_SCRIPTS=1024
        const val MAX_MANIFEST=32*1024*1024
        const val MAX_TOTAL=2L*1024*1024*1024
        private val idPattern=Regex("[0-9a-f]{32}")
        private fun id()=UUID.randomUUID().toString().replace("-","")
        private fun name(value:String)=value.also{require(it.isNotBlank()&&it.length<=120)}
    }
    data class Imported(val scripts:List<String>,val videos:List<String>)
    private val library=WallpaperLibrary(context)
    fun export(uri:Uri){
        (context.contentResolver.openOutputStream(uri,"wt") ?: error("Cannot open archive")).use(::write)
    }
    fun importFrom(uri:Uri):Imported=(context.contentResolver.openInputStream(uri) ?: error("Cannot open archive")).use(::read)
    fun write(output:OutputStream)=synchronized(WallpaperLibrary.LOCK){
        library.captureActiveScript()
        val scripts=library.scripts();val videos=library.videos()
        require(scripts.size<=MAX_SCRIPTS&&videos.size<=MAX_VIDEOS)
        val scriptArray=JSONArray()
        scripts.forEach{scriptArray.put(JSONObject().put("name",name(it.name)).put("source",it.source))}
        val videoArray=JSONArray()
        var bytes=0L
        videos.forEach{id->
            val size=VideoWallpaperStore.file(context,id).length()
            require(size in 12L..VideoPolicy.MAX_BYTES.toLong())
            bytes+=size
            videoArray.put(JSONObject().put("id",id).put("name",name(library.videoName(id))).put("size",size))
        }
        val manifest=JSONObject().put("type","dp-wallpaper-library").put("schema",1)
            .put("scripts",scriptArray).put("videos",videoArray).toString().toByteArray(Charsets.UTF_8)
        require(manifest.size<=MAX_MANIFEST&&bytes+manifest.size<=MAX_TOTAL)
        ZipOutputStream(BufferedOutputStream(output)).use{zip->
            zip.putNextEntry(ZipEntry("manifest.json"));zip.write(manifest);zip.closeEntry()
            for(id in videos){
                zip.putNextEntry(ZipEntry("videos/$id.mp4"))
                VideoWallpaperStore.file(context,id).inputStream().use{VideoPolicy.copy(it,zip)}
                zip.closeEntry()
            }
        }
    }
    private fun manifest(zip:ZipInputStream):ByteArray{
        val out=ByteArrayOutputStream()
        val buf=ByteArray(32768)
        while(true){
            check(!Thread.currentThread().isInterrupted)
            val n=zip.read(buf);if(n<0)break
            require(n>0&&out.size()+n<=MAX_MANIFEST)
            out.write(buf,0,n)
        }
        return out.toByteArray()
    }
    private data class Video(val localId:String,val title:String,val size:Long)
    fun read(input:InputStream):Imported=synchronized(WallpaperLibrary.LOCK){
        check(!Thread.currentThread().isInterrupted)
        ZipInputStream(BufferedInputStream(input)).use{zip->
            val first=zip.nextEntry ?: error("Missing manifest")
            require(first.name=="manifest.json"&&!first.isDirectory)
            val raw=manifest(zip);zip.closeEntry()
            val root=JSONObject(String(raw,Charsets.UTF_8))
            require(root.getString("type")=="dp-wallpaper-library"&&root.getInt("schema")==1)
            val sources=root.getJSONArray("scripts");val media=root.getJSONArray("videos")
            require(sources.length()<=MAX_SCRIPTS&&media.length()<=MAX_VIDEOS)
            val scripts=(0 until sources.length()).map{i->
                val obj=sources.getJSONObject(i);val source=obj.getString("source")
                WallpaperDsl.parse(source)
                WallpaperLibrary.Script(id(),name(obj.getString("name")),source)
            }
            val videos=linkedMapOf<String,Video>()
            var total=raw.size.toLong()
            for(i in 0 until media.length()){
                val obj=media.getJSONObject(i);val old=obj.getString("id")
                require(idPattern.matches(old)&&old !in videos)
                val size=obj.getLong("size")
                require(size in 12L..VideoPolicy.MAX_BYTES.toLong())
                total+=size;require(total<=MAX_TOTAL)
                videos[old]=Video(id(),name(obj.getString("name")),size)
            }
            val names=videos.values.associate{it.localId to it.title}
            library.beginImport(names.keys)
            var attemptedCommit=false
            try{
                val seen=hashSetOf<String>()
                while(true){
                    val entry=zip.nextEntry ?: break
                    require(!entry.isDirectory&&entry.name.startsWith("videos/")&&entry.name.endsWith(".mp4"))
                    val key=entry.name.removePrefix("videos/").removeSuffix(".mp4")
                    val video=videos[key] ?: error("Unexpected video")
                    require(seen.add(key))
                    VideoWallpaperStore.stage(context,zip,video.localId)
                    require(VideoWallpaperStore.file(context,video.localId).length()==video.size)
                    zip.closeEntry()
                }
                require(seen==videos.keys)
                check(!Thread.currentThread().isInterrupted)
                attemptedCommit=true
                check(library.finishImport(scripts,names))
                Imported(scripts.map{it.id},names.keys.toList())
            }catch(e:Exception){
                if(!attemptedCommit)runCatching{library.recoverImport()}
                throw e
            }
        }
    }
}
