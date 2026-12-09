// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import com.dpsmpx.dplauncher.core.WallpaperDsl
import org.json.JSONObject
import java.util.UUID

/** Library metadata is independent of the currently applied wallpaper and workspace restore. */
internal class WallpaperLibrary(context:Context){
    private val app=context.applicationContext
    private val prefs=app.getSharedPreferences("wallpaper-library",Context.MODE_PRIVATE)
    data class Script(val id:String,val name:String,val source:String)
    companion object{
        internal val LOCK=Any()
        const val ACTIVE_SCRIPT="dpWallpaperLibraryScriptId"
        private const val PENDING="import.pending"
        private const val PENDING_SCRIPTS="import.pending.scripts"
        private val idPattern=Regex("[0-9a-f]{32}")
        fun pendingVideoIds(context:Context):Set<String>{
            val p=context.applicationContext.getSharedPreferences("wallpaper-library",Context.MODE_PRIVATE)
            return p.getStringSet(PENDING,emptySet()).orEmpty().toSet().also{ids->
                require(ids.size<=WallpaperLibraryArchive.MAX_VIDEOS&&ids.all{idPattern.matches(it)})
            }
        }
    }
    private fun pendingScriptIds():Set<String> = prefs.getStringSet(PENDING_SCRIPTS,emptySet()).orEmpty().toSet().also{ids->
        require(ids.size<=WallpaperLibraryArchive.MAX_SCRIPTS&&ids.all{idPattern.matches(it)})
    }
    fun beginImport(ids:Set<String>,scriptIds:Set<String> = emptySet())=synchronized(LOCK){
        check(!prefs.contains(PENDING)&&!prefs.contains(PENDING_SCRIPTS))
        require(ids.size<=WallpaperLibraryArchive.MAX_VIDEOS&&ids.all{idPattern.matches(it)})
        require(ids.none{VideoWallpaperStore.file(app,it).exists()})
        require(scriptIds.size<=WallpaperLibraryArchive.MAX_SCRIPTS&&scriptIds.all{idPattern.matches(it)})
        val existing=readScripts()
        require(scriptIds.none{existing.has(it)||DslImageStore.generationExists(app,it)||DslImageStore.generation(app)==it})
        check(prefs.edit().putStringSet(PENDING,ids.toSet()).putStringSet(PENDING_SCRIPTS,scriptIds.toSet()).commit())
    }
    fun finishImport(scripts:List<Script>,videos:Map<String,String>):Boolean=synchronized(LOCK){
        check(prefs.contains(PENDING)&&pendingVideoIds(app)==videos.keys)
        check(pendingScriptIds()==scripts.map{it.id}.toSet())
        require(videos.keys.all{VideoWallpaperStore.file(app,it).isFile})
        val obj=readScripts()
        for(script in scripts){
            require(idPattern.matches(script.id)&&!obj.has(script.id))
            WallpaperDsl.parse(script.source)
            require(script.name.isNotBlank()&&script.name.length<=120)
            obj.put(script.id,JSONObject().put("name",script.name).put("source",script.source))
        }
        val editor=prefs.edit().putString("scripts",obj.toString())
        videos.forEach{(id,name)->editor.putString("video."+id,name)}
        scripts.forEach{editor.putBoolean(imageKey(it.id),true)}
        // Single preference commit publishes both scripts and video names and releases
        // the visibility barrier for staged files. On uncertain commit never delete them.
        editor.remove(PENDING).remove(PENDING_SCRIPTS).commit()
    }
    fun recoverImport()=synchronized(LOCK){
        if(!prefs.contains(PENDING)&&!prefs.contains(PENDING_SCRIPTS))return@synchronized
        val existing=readScripts()
        for(id in pendingScriptIds()){
            check(!existing.has(id)&&DslImageStore.generation(app)!=id)
            DslImageStore.deleteGeneration(app,id)
            check(!DslImageStore.generationExists(app,id))
        }
        for(id in pendingVideoIds(app)){
            check(id!=VideoWallpaperStore.selected(app))
            VideoWallpaperStore.delete(app,id)
            check(!VideoWallpaperStore.file(app,id).exists())
        }
        check(prefs.edit().remove(PENDING).remove(PENDING_SCRIPTS).commit())
    }
    private fun readScripts()=JSONObject(prefs.getString("scripts","{}") ?: "{}")
    fun scripts():List<Script> = synchronized(LOCK){
        val obj=readScripts()
        obj.keys().asSequence().map{ id->
            val entry=obj.getJSONObject(id)
            Script(id,entry.getString("name"),entry.getString("source"))
        }.sortedWith(compareBy<Script>{it.name.lowercase()}.thenBy{it.id}).toList()
    }
    fun saveScript(id:String?,name:String,source:String):Script = synchronized(LOCK){
        WallpaperDsl.parse(source)
        require(name.isNotBlank()&&name.length<=120)
        val obj=readScripts()
        val key=id ?: UUID.randomUUID().toString().replace("-","")
        require(id==null||obj.has(key))
        obj.put(key,JSONObject().put("name",name).put("source",source))
        val editor=prefs.edit().putString("scripts",obj.toString())
        if(id==null)editor.putBoolean(imageKey(key),true)
        check(editor.commit())
        Script(key,name,source)
    }
    private fun imageKey(id:String)="images."+id
    fun ensureImages(id:String):String=synchronized(LOCK){
        require(idPattern.matches(id)&&readScripts().has(id))
        if(!prefs.getBoolean(imageKey(id),false)){
            // Old entries shared the legacy slots. Copy once, never delete the original.
            DslImageStore.copyGeneration(app,DslImageStore.generation(app),id)
            check(prefs.edit().putBoolean(imageKey(id),true).commit())
        }
        id
    }
    /** Preserve every pre-namespace entry before an active-media restore can retire shared slots. */
    fun migrateLegacyImages()=synchronized(LOCK){
        val obj=readScripts()
        val legacy=DslImageStore.generation(app)
        for(id in obj.keys()){
            require(idPattern.matches(id))
            if(!prefs.getBoolean(imageKey(id),false)){
                DslImageStore.copyGeneration(app,legacy,id)
                check(prefs.edit().putBoolean(imageKey(id),true).commit())
            }
        }
    }
    private data class ImageIdentity(val id:String,val source:String,val raw:String,val valid:Boolean)
    @Volatile private var imageIdentity:ImageIdentity?=null
    fun imageGeneration():String?{
        // Rendering must not wait behind ZIP streaming or parse the full library
        // every frame. SharedPreferences strings are immutable; cache only one
        // selected entry and invalidate on source, ID or metadata changes.
        val ui=DpWallpaperSettings.prefs(app).all
        val id=ui[ACTIVE_SCRIPT] as? String
        val source=ui["dpWallpaperDsl"] as? String
        if(id!=null&&source!=null&&idPattern.matches(id)&&prefs.getBoolean(imageKey(id),false)){
            val raw=prefs.getString("scripts","{}") ?: "{}"
            val old=imageIdentity
            val valid=if(old!=null&&old.id==id&&old.source==source&&old.raw==raw)old.valid else{
                val matches=runCatching{JSONObject(raw).optJSONObject(id)?.optString("source")==source}.getOrDefault(false)
                imageIdentity=ImageIdentity(id,source,raw,matches)
                matches
            }
            if(valid)return id
        }else imageIdentity=null
        return (ui[DslImageStore.GENERATION] as? String)?.takeIf{idPattern.matches(it)}
    }
    fun activeScript():Script? = synchronized(LOCK){
        val ui=DpWallpaperSettings.prefs(app)
        val source=ui.getString("dpWallpaperDsl",null) ?: return@synchronized null
        val id=ui.getString(ACTIVE_SCRIPT,null) ?: return@synchronized null
        val entry=readScripts().optJSONObject(id) ?: return@synchronized null
        if(entry.optString("source")==source)Script(id,entry.getString("name"),source) else null
    }
    fun captureActiveScript():Script? = synchronized(LOCK){
        val ui=DpWallpaperSettings.prefs(app)
        val source=ui.getString("dpWallpaperDsl",null) ?: return@synchronized null
        activeScript()?.let{ensureImages(it.id);return@synchronized it}
        // A source-only restore may contain different images even if its code matches.
        // Capture as a distinct entry, preserving both versions.
        val item=createWithImages(app.getString(R.string.wallpaper_library_legacy),source,DslImageStore.generation(app))
        check(ui.edit().putString(ACTIVE_SCRIPT,item.id).commit())
        item
    }
    fun activate(script:Script):Boolean=synchronized(LOCK){
        require(scripts().any{it==script})
        ensureImages(script.id)
        val ui=DpWallpaperSettings.prefs(app)
        ui.edit().putString("dpWallpaperDsl",script.source).putString(ACTIVE_SCRIPT,script.id)
            .putBoolean("dpWallpaperInside",true).remove(GifWallpaperStore.KEY).remove("dpWallpaperSolid").commit()
    }
    fun deactivate(id:String):Boolean=synchronized(LOCK){
        if(activeScript()?.id!=id)return@synchronized true
        DpWallpaperSettings.prefs(app).edit().remove("dpWallpaperDsl").remove(ACTIVE_SCRIPT).commit()
    }
    fun deleteScript(id:String):Boolean = synchronized(LOCK){
        val obj=readScripts()
        require(idPattern.matches(id))
        if(activeScript()?.id==id)return@synchronized false
        obj.remove(id)
        val ok=prefs.edit().putString("scripts",obj.toString()).remove(imageKey(id)).commit()
        if(ok)DslImageStore.deleteGeneration(app,id)
        ok
    }
    enum class Sort{RECENT,NAME,SIZE}
    var videoSort:Sort
        get()=runCatching{Sort.valueOf(prefs.getString("videoSort","RECENT") ?: "RECENT")}.getOrDefault(Sort.RECENT)
        set(value){check(prefs.edit().putString("videoSort",value.name).commit())}
    fun videos():List<String>{
        val ids=VideoWallpaperStore.saved(app)
        return when(videoSort){
            Sort.RECENT->ids
            Sort.NAME->ids.sortedWith(compareBy<String>{videoName(it).lowercase(java.util.Locale.ROOT)}.thenBy{it})
            Sort.SIZE->ids.sortedWith(compareByDescending<String>{VideoWallpaperStore.file(app,it).length()}.thenBy{it})
        }
    }
    fun videoBytes(ids:List<String>):Long=ids.sumOf{VideoWallpaperStore.file(app,it).length()}
    private fun createWithImages(name:String,source:String,from:String?):Script{
        WallpaperDsl.parse(source)
        require(name.isNotBlank()&&name.length<=120)
        val item=Script(UUID.randomUUID().toString().replace("-",""),name,source)
        beginImport(emptySet(),setOf(item.id))
        var attempted=false
        try{
            DslImageStore.copyGeneration(app,from,item.id)
            attempted=true
            check(finishImport(listOf(item),emptyMap()))
            return item
        }catch(e:Exception){
            if(!attempted)runCatching{recoverImport()}
            throw e
        }
    }
    fun duplicateScript(id:String,name:String):Script=synchronized(LOCK){
        val original=scripts().single{it.id==id}
        ensureImages(id)
        createWithImages(name,original.source,id)
    }
    fun videoName(id:String):String=prefs.getString("video."+id,null) ?: app.getString(R.string.wallpaper_library_video_name,id.take(8))
    fun renameVideo(id:String,name:String):Boolean{
        require(VideoWallpaperStore.file(app,id).isFile&&name.isNotBlank()&&name.length<=120)
        return prefs.edit().putString("video."+id,name).commit()
    }
    fun forgetVideo(id:String){prefs.edit().remove("video."+id).apply()}
}
