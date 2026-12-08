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
    companion object{private val LOCK=Any()}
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
        check(prefs.edit().putString("scripts",obj.toString()).commit())
        Script(key,name,source)
    }
    fun captureActiveScript():Script? = synchronized(LOCK){
        val source=DpWallpaperSettings.prefs(app).getString("dpWallpaperDsl",null) ?: return@synchronized null
        scripts().firstOrNull{it.source==source} ?: saveScript(null,app.getString(R.string.wallpaper_library_legacy),source)
    }
    fun deleteScript(id:String):Boolean = synchronized(LOCK){
        val obj=readScripts()
        obj.remove(id)
        prefs.edit().putString("scripts",obj.toString()).commit()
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
    fun duplicateScript(id:String,name:String):Script=synchronized(LOCK){
        val original=scripts().single{it.id==id}
        saveScript(null,name,original.source)
    }
    fun videoName(id:String):String=prefs.getString("video."+id,null) ?: app.getString(R.string.wallpaper_library_video_name,id.take(8))
    fun renameVideo(id:String,name:String):Boolean{
        require(VideoWallpaperStore.file(app,id).isFile&&name.isNotBlank()&&name.length<=120)
        return prefs.edit().putString("video."+id,name).commit()
    }
    fun forgetVideo(id:String){prefs.edit().remove("video."+id).apply()}
}
