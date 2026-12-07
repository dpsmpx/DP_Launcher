// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.util.AtomicFile
import com.dpsmpx.dplauncher.core.Workspace
import org.json.JSONObject
import java.io.File
import java.io.ByteArrayOutputStream

class BackupDocuments(private val context:Context,private val store:WorkspaceStore) {
    companion object {
        const val MAX_BYTES=8*1024*1024
        // Permission-dependent settings and search/usage history are deliberately excluded.
        private val boolKeys=setOf("quickEnabled","quickDescendants","flatFolder","quickRow","fixedDesktop","independentLayout","extendedSearch","recommendUnused","edgeAuto","hideStatus","dockEnabled","dpWallpaperInside","dpWallpaperStill")
        private val intKeys=mapOf("cellDp" to 40..72,"iconDp" to 20..40,"unusedDays" to 1..365,"edgeLeft" to 0..48,"edgeRight" to 0..48,"wallpaperDim" to 0..100,"dpWallpaperFps" to 5..30,"dpWallpaperSpeed" to 0..200,"dpWallpaperIntensity" to 0..100)
        private val stringKeys=setOf("emptySearch","aliases","workspaceTint","orientationMode","dockMode","dockIds","uiTheme","iconPack","iconOverrides","dpWallpaperPreset","dpWallpaperPalette","dpWallpaperDsl","dpWallpaperSolid")
    }
    data class Decoded(val workspace:Workspace,val settings:Map<String,Any>)
    fun encode(w:Workspace,prefs:SharedPreferences):String{
        return encodeSettings(w,prefs.all.filterValues{it!=null}.mapValues{it.value!!})
    }
    fun encodeSettings(w:Workspace,values:Map<String,Any>):String{
        val settings=JSONObject()
        for((k,v) in values){
            if((k in boolKeys&&v is Boolean)||(k in intKeys&&v is Int)||(k in stringKeys&&v is String))settings.put(k,v)
        }
        return JSONObject().put("type","dp-launcher-backup").put("schema",1).put("createdAt",System.currentTimeMillis())
            .put("workspace",JSONObject(store.encodeWorkspace(w))).put("settings",settings).toString(2)
    }
    fun decode(raw:String):Decoded{
        require(raw.toByteArray(Charsets.UTF_8).size<=MAX_BYTES)
        val root=JSONObject(raw)
        require(root.getString("type")=="dp-launcher-backup"&&root.getInt("schema")==1)
        val w=store.decodeWorkspace(root.getJSONObject("workspace").toString())
        require(w.snapshot().all{it.id==Workspace.ARCHIVE||(it.portrait<=10000&&it.landscape<=10000)})
        val data=root.optJSONObject("settings") ?: JSONObject()
        val settings=linkedMapOf<String,Any>()
        for(k in boolKeys){if(data.has(k)){val v=data.get(k);require(v is Boolean);settings[k]=v}}
        for((k,range) in intKeys){if(data.has(k)){val v=data.get(k);require(v is Int&&v in range);settings[k]=v}}
        if(data.has("emptySearch")){
            val v=data.getString("emptySearch");require(v in listOf("HISTORY","RECENT","FREQUENT"));settings["emptySearch"]=v
        }
        if(data.has("workspaceTint")){val v=data.getString("workspaceTint");require(v in listOf("SLATE","BLACK","BLUE","GREEN"));settings["workspaceTint"]=v}
        if(data.has("orientationMode")){val v=data.getString("orientationMode");require(v in listOf("AUTO","PORTRAIT","LANDSCAPE"));settings["orientationMode"]=v}
        if(data.has("dockMode")){val v=data.getString("dockMode");require(v in listOf("MANUAL","RECENT","FREQUENT"));settings["dockMode"]=v}
        if(data.has("uiTheme")){val v=data.getString("uiTheme");require(v in listOf("DARK","LIGHT"));settings["uiTheme"]=v}
        if(data.has("dpWallpaperPreset")){
            val v=data.get("dpWallpaperPreset");require(v is String&&com.dpsmpx.dplauncher.core.WallpaperPreset.values().any{it.name==v})
            settings["dpWallpaperPreset"]=v
        }
        if(data.has("dpWallpaperPalette")){
            val v=data.get("dpWallpaperPalette");require(v is String&&com.dpsmpx.dplauncher.core.WallpaperPalette.values().any{it.name==v})
            settings["dpWallpaperPalette"]=v
        }
        if(data.has("dpWallpaperSolid")){
            val v=data.get("dpWallpaperSolid");require(v is String)
            com.dpsmpx.dplauncher.core.SolidWallpaper.parse(v);settings["dpWallpaperSolid"]=v
        }
        if(data.has("dpWallpaperDsl")){
            val v=data.get("dpWallpaperDsl");require(v is String)
            com.dpsmpx.dplauncher.core.WallpaperDsl.parse(v);settings["dpWallpaperDsl"]=v
        }
        if(data.has("iconPack")){
            val v=data.get("iconPack")
            require(v is String&&(v.isEmpty()||v.length<=255&&v.matches(Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+"))))
            settings["iconPack"]=v
        }
        if(data.has("iconOverrides")){
            val v=data.get("iconOverrides");require(v is String)
            IconOverrideCodec.decode(v)
            settings["iconOverrides"]=v
        }
        if(data.has("dockIds")){
            val v=data.getString("dockIds");val a=org.json.JSONArray(v);require(a.length()<=12)
            val ids=(0 until a.length()).map{require(a.get(it) is String);a.getString(it)}
            require(ids.all{it.length<=4096}&&ids.distinct().size==ids.size);settings["dockIds"]=v
        }
        if(data.has("aliases")){
            val v=data.getString("aliases");require(v.length<=512000)
            val aliases=JSONObject(v);require(aliases.length()<=10000)
            for(k in aliases.keys()){
                val a=aliases.getJSONArray(k);require(a.length()<=20)
                for(i in 0 until a.length())require(a.get(i) is String&&a.getString(i).length<=4096)
            };settings["aliases"]=v
        }
        return Decoded(w,settings)
    }
    fun applySettings(prefs:SharedPreferences,values:Map<String,Any>):Boolean{
        val editor=prefs.edit()
        (boolKeys+intKeys.keys+stringKeys).forEach{editor.remove(it)}
        values.forEach{(k,v)->when(v){is Boolean->editor.putBoolean(k,v);is Int->editor.putInt(k,v);is String->editor.putString(k,v)}}
        return editor.commit()
    }
    fun read(uri:Uri):String{
        val input=context.contentResolver.openInputStream(uri) ?: error("Cannot open document")
        return input.use{stream->
            val out=ByteArrayOutputStream();val buffer=ByteArray(8192)
            while(true){val n=stream.read(buffer);if(n<0)break;require(out.size()+n<=12*1024*1024);out.write(buffer,0,n)}
            out.toString("UTF-8")
        }
    }
    fun write(uri:Uri,raw:String){
        val bytes=raw.toByteArray(Charsets.UTF_8);require(bytes.size<=12*1024*1024)
        val stream=context.contentResolver.openOutputStream(uri,"wt") ?: error("Cannot open destination")
        stream.use{it.write(bytes)}
    }
    fun recovery(raw:String){
        val file=AtomicFile(File(context.filesDir,"before-import.json"))
        val stream=file.startWrite()
        try{stream.write(raw.toByteArray(Charsets.UTF_8));file.finishWrite(stream)}
        catch(e:Exception){file.failWrite(stream);throw e}
    }
    fun recoveryText():String=String(AtomicFile(File(context.filesDir,"before-import.json")).readFully(),Charsets.UTF_8)
}
