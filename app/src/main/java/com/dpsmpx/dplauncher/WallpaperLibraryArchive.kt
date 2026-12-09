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
 * Schema 2 includes per-script images; schema 1 remains importable.
 * Active wallpaper configuration and GIF use WallpaperMediaArchive. */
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
        writeSelection(output,library.scripts().map{it.id}.toSet(),library.videos().toSet())
    }
    internal fun writeSelection(output:OutputStream,scriptIds:Set<String>,videoIds:Set<String>)=synchronized(WallpaperLibrary.LOCK){
        val scripts=library.scripts().filter{it.id in scriptIds}
        val videos=library.videos().filter{it in videoIds}
        require(scripts.size==scriptIds.size&&videos.size==videoIds.size)
        require(scripts.size<=MAX_SCRIPTS&&videos.size<=MAX_VIDEOS)
        val scriptArray=JSONArray()
        var bytes=0L
        val imageSizes=linkedMapOf<Pair<String,Int>,Int>()
        scripts.forEach{script->
            library.ensureImages(script.id)
            val images=JSONArray()
            for(slot in 1..4){
                val data=DslImageStore.bytes(context,slot,script.id) ?: continue
                require(data.size in 1..DslImageStore.MAX_BYTES)
                bytes+=data.size;require(bytes<=MAX_TOTAL)
                imageSizes[script.id to slot]=data.size
                images.put(JSONObject().put("slot",slot).put("size",data.size))
            }
            scriptArray.put(JSONObject().put("id",script.id).put("name",name(script.name)).put("source",script.source).put("images",images))
        }
        val videoArray=JSONArray()
        val videoSizes=linkedMapOf<String,Long>()
        videos.forEach{id->
            val size=VideoWallpaperStore.file(context,id).length()
            require(size in 12L..VideoPolicy.MAX_BYTES.toLong())
            bytes+=size;require(bytes<=MAX_TOTAL)
            videoSizes[id]=size
            videoArray.put(JSONObject().put("id",id).put("name",name(library.videoName(id))).put("size",size))
        }
        val manifest=JSONObject().put("type","dp-wallpaper-library").put("schema",2)
            .put("scripts",scriptArray).put("videos",videoArray).toString().toByteArray(Charsets.UTF_8)
        require(manifest.size<=MAX_MANIFEST&&bytes+manifest.size<=MAX_TOTAL)
        ZipOutputStream(BufferedOutputStream(output)).use{zip->
            zip.putNextEntry(ZipEntry("manifest.json"));zip.write(manifest);zip.closeEntry()
            for((key,size) in imageSizes){
                val (id,slot)=key
                val data=requireNotNull(DslImageStore.bytes(context,slot,id))
                require(data.size==size)
                zip.putNextEntry(ZipEntry("images/$id/$slot.bin"));zip.write(data);zip.closeEntry()
            }
            for(id in videos){
                zip.putNextEntry(ZipEntry("videos/$id.mp4"))
                val written=VideoWallpaperStore.file(context,id).inputStream().use{VideoPolicy.copy(it,zip)}
                require(written==videoSizes.getValue(id))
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
    /** Reject oversized entries during streaming, before writing excess bytes. Does not close ZIP. */
    private class ExactEntry(private val input:InputStream,private val size:Long):InputStream(){
        private var remaining=size
        override fun read():Int{
            if(remaining==0L){require(input.read()==-1){"Entry exceeds declared size"};return -1}
            val value=input.read()
            require(value>=0){"Truncated archive entry"}
            remaining--;return value
        }
        override fun read(buffer:ByteArray,offset:Int,length:Int):Int{
            if(length==0)return 0
            if(remaining==0L){require(input.read()==-1){"Entry exceeds declared size"};return -1}
            val count=input.read(buffer,offset,minOf(length.toLong(),remaining).toInt())
            require(count>0){"Truncated archive entry"}
            remaining-=count;return count
        }
        override fun close(){ /* The archive owns the stream. */ }
    }
    private data class Video(val localId:String,val title:String,val size:Long)
    private data class Image(val localId:String,val slot:Int,val size:Int)
    fun read(input:InputStream):Imported=synchronized(WallpaperLibrary.LOCK){
        check(!Thread.currentThread().isInterrupted)
        ZipInputStream(BufferedInputStream(input)).use{zip->
            val first=zip.nextEntry ?: error("Missing manifest")
            require(first.name=="manifest.json"&&!first.isDirectory)
            val raw=manifest(zip);zip.closeEntry()
            val root=JSONObject(String(raw,Charsets.UTF_8))
            val schema=root.getInt("schema")
            require(root.getString("type")=="dp-wallpaper-library"&&schema in 1..2)
            val sources=root.getJSONArray("scripts");val media=root.getJSONArray("videos")
            require(sources.length()<=MAX_SCRIPTS&&media.length()<=MAX_VIDEOS)
            var total=raw.size.toLong()
            val imageEntries=linkedMapOf<String,Image>()
            val oldScripts=hashSetOf<String>()
            val scripts=(0 until sources.length()).map{i->
                val obj=sources.getJSONObject(i);val source=obj.getString("source")
                WallpaperDsl.parse(source)
                val local=id()
                if(schema==2){
                    val old=obj.getString("id")
                    require(idPattern.matches(old)&&oldScripts.add(old))
                    val images=obj.getJSONArray("images");require(images.length()<=4)
                    val slots=hashSetOf<Int>()
                    for(j in 0 until images.length()){
                        val image=images.getJSONObject(j)
                        val slot=image.getInt("slot");val size=image.getInt("size")
                        require(slot in 1..4&&slots.add(slot)&&size in 1..DslImageStore.MAX_BYTES)
                        total+=size;require(total<=MAX_TOTAL)
                        imageEntries["images/$old/$slot.bin"]=Image(local,slot,size)
                    }
                }
                WallpaperLibrary.Script(local,name(obj.getString("name")),source)
            }
            val videos=linkedMapOf<String,Video>()
            for(i in 0 until media.length()){
                val obj=media.getJSONObject(i);val old=obj.getString("id")
                require(idPattern.matches(old)&&old !in videos)
                val size=obj.getLong("size")
                require(size in 12L..VideoPolicy.MAX_BYTES.toLong())
                total+=size;require(total<=MAX_TOTAL)
                videos[old]=Video(id(),name(obj.getString("name")),size)
            }
            val names=videos.values.associate{it.localId to it.title}
            library.beginImport(names.keys,scripts.map{it.id}.toSet())
            var attemptedCommit=false
            try{
                val seen=hashSetOf<String>()
                while(true){
                    val entry=zip.nextEntry ?: break
                    require(!entry.isDirectory&&seen.add(entry.name))
                    val image=imageEntries[entry.name]
                    if(image!=null){
                        val data=DslImageStore.read(ExactEntry(zip,image.size.toLong()))
                        require(data.size==image.size)
                        DslImageStore.save(context,image.slot,data,image.localId)
                    }else{
                        require(entry.name.startsWith("videos/")&&entry.name.endsWith(".mp4"))
                        val key=entry.name.removePrefix("videos/").removeSuffix(".mp4")
                        val video=videos[key] ?: error("Unexpected video")
                        VideoWallpaperStore.stage(context,ExactEntry(zip,video.size),video.localId)
                        require(VideoWallpaperStore.file(context,video.localId).length()==video.size)
                    }
                    zip.closeEntry()
                }
                require(seen==imageEntries.keys+videos.keys.map{"videos/$it.mp4"})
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
