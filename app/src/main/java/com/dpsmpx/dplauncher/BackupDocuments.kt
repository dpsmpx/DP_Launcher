// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.util.AtomicFile
import com.dpsmpx.dplauncher.core.Workspace
import org.json.JSONObject
import java.io.File

class BackupDocuments(private val context:Context,private val store:WorkspaceStore) {
    companion object {
        const val MAX_BYTES=8*1024*1024
        // Never silently substitute U+FFFD for damaged external backup bytes.
        internal fun decodeUtf8(bytes:ByteArray):String=Charsets.UTF_8.newDecoder()
            .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
            .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
            .decode(java.nio.ByteBuffer.wrap(bytes)).toString()
        // Permission-dependent settings and search/usage history are deliberately excluded.
        private val boolKeys=setOf("autoCategories","quickEnabled","flatFolder","quickRow","fixedDesktop","independentLayout","extendedSearch","recommendUnused","edgeAuto","hideStatus","dockEnabled","dpWallpaperInside","dpWallpaperStill")
        private val intKeys=mapOf("cellDp" to 40..72,"iconDp" to 20..40,"unusedDays" to 1..365,"edgeLeft" to 0..48,"edgeRight" to 0..48,"wallpaperDim" to 0..100,"dpWallpaperVideoTint" to 0..100,"dpWallpaperFps" to 5..30,"dpWallpaperSpeed" to 0..200,"dpWallpaperIntensity" to 0..100)
        private val stringKeys=setOf("webSearchEngine","searchOrder","emptySearch","aliases","workspaceTint","orientationMode","dockMode","dockIds","uiTheme","iconPack","iconOverrides","dpWallpaperPreset","dpWallpaperPalette","dpWallpaperDsl","dpWallpaperSolid","folderOpenPosition")
        internal fun isPortableSetting(key:String?)=key!=null&&(key in boolKeys||key in intKeys||key in stringKeys)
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
        require(root.get("type")=="dp-launcher-backup"&&root.get("schema")==1)
        val w=store.decodeWorkspace(root.getJSONObject("workspace").toString())
        require(w.snapshot().all{it.id==Workspace.ARCHIVE||(it.portrait<=10000&&it.landscape<=10000)})
        val data=if(root.has("settings"))root.getJSONObject("settings") else JSONObject()
        fun string(key:String):String=data.get(key).let{require(it is String);it}
        val settings=linkedMapOf<String,Any>()
        for(k in boolKeys){if(data.has(k)){val v=data.get(k);require(v is Boolean);settings[k]=v}}
        for((k,range) in intKeys){if(data.has(k)){val v=data.get(k);require(v is Int&&v in range);settings[k]=v}}
        if(data.has("emptySearch")){
            val v=string("emptySearch");require(v in listOf("HISTORY","RECENT","FREQUENT"));settings["emptySearch"]=v
        }
        if(data.has("workspaceTint")){val v=string("workspaceTint");require(v in listOf("SLATE","BLACK","BLUE","GREEN"));settings["workspaceTint"]=v}
        if(data.has("orientationMode")){val v=string("orientationMode");require(v in listOf("AUTO","PORTRAIT","LANDSCAPE"));settings["orientationMode"]=v}
        if(data.has("dockMode")){val v=string("dockMode");require(v in listOf("MANUAL","RECENT","FREQUENT"));settings["dockMode"]=v}
        if(data.has("searchOrder")){
            val v=string("searchOrder");require(com.dpsmpx.dplauncher.core.SearchOrder.entries.any{it.name==v});settings["searchOrder"]=v
        }
        if(data.has("webSearchEngine")){
            val v=string("webSearchEngine");require(com.dpsmpx.dplauncher.core.WebSearchEngine.entries.any{it.name==v});settings["webSearchEngine"]=v
        }
        if(data.has("folderOpenPosition")){
            val v=string("folderOpenPosition")
            require(com.dpsmpx.dplauncher.core.FolderOpenPosition.entries.any{it.name==v})
            settings["folderOpenPosition"]=v
        }
        if(data.has("uiTheme")){val v=string("uiTheme");require(v in listOf("DARK","LIGHT"));settings["uiTheme"]=v}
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
            val v=string("dockIds");val a=org.json.JSONArray(v);require(a.length()<=12)
            val ids=(0 until a.length()).map{require(a.get(it) is String);a.getString(it)}
            require(ids.all{it.length<=4096}&&ids.distinct().size==ids.size);settings["dockIds"]=v
        }
        if(data.has("aliases")){
            val v=string("aliases");require(v.length<=512000)
            val aliases=JSONObject(v);require(aliases.length()<=10000)
            for(k in aliases.keys()){
                val a=aliases.getJSONArray(k);require(a.length()<=20)
                for(i in 0 until a.length())require(a.get(i) is String&&a.getString(i).length<=4096)
            };settings["aliases"]=v
        }
        return Decoded(w,settings)
    }
    fun applySettings(prefs:SharedPreferences,values:Map<String,Any>):Boolean=
        applySettingsWithIdentity(prefs,values,false,null)

    /** Only the private undo journal can restore a local script ID. Portable backups never carry it. */
    internal fun applySettingsWithIdentity(prefs:SharedPreferences,values:Map<String,Any>,restoreIdentity:Boolean,activeId:String?):Boolean{
        require(values.all{(k,v)->(k in boolKeys&&v is Boolean)||(k in intKeys&&v is Int&&v in intKeys.getValue(k))||(k in stringKeys&&v is String)}){"Unsupported backup setting"}
        require(values["folderOpenPosition"]==null||com.dpsmpx.dplauncher.core.FolderOpenPosition.entries.any{it.name==values["folderOpenPosition"]}){"Unsupported folder position"}
        require(activeId==null||(restoreIdentity&&activeId.matches(Regex("[0-9a-f]{32}"))&&values["dpWallpaperDsl"] is String))
        val before=prefs.all
        val source=values["dpWallpaperDsl"] as? String
        val editor=prefs.edit()
        (boolKeys+intKeys.keys+stringKeys).forEach{editor.remove(it)}
        values.forEach{(k,v)->when(v){is Boolean->editor.putBoolean(k,v);is Int->editor.putInt(k,v);is String->editor.putString(k,v)}}
        if(restoreIdentity){
            if(activeId==null)editor.remove(WallpaperLibrary.ACTIVE_SCRIPT)
            else editor.putString(WallpaperLibrary.ACTIVE_SCRIPT,activeId)
        }else if(source==null||before["dpWallpaperDsl"]!=source){
            // A different source must never inherit the old entry's local image identity.
            editor.remove(WallpaperLibrary.ACTIVE_SCRIPT)
        }
        if(!editor.commit())return false
        // Commit is necessary, but verify the exact portable snapshot and local
        // identity before allowing the caller to discard its durable undo log.
        val expectedIdentity=when{
            restoreIdentity->activeId
            source==null||before["dpWallpaperDsl"]!=source->null
            else->before[WallpaperLibrary.ACTIVE_SCRIPT]
        }
        val committed=prefs.all
        return committed.filterKeys{isPortableSetting(it)}==values&&
            committed[WallpaperLibrary.ACTIVE_SCRIPT]==expectedIdentity
    }
    fun read(uri:Uri):String{
        val input=context.contentResolver.openInputStream(uri) ?: error("Cannot open document")
        return input.use{decodeUtf8(PrivateStorage.readBounded(it,12*1024*1024))}
    }
    fun write(uri:Uri,raw:String){
        val bytes=raw.toByteArray(Charsets.UTF_8);require(bytes.size<=12*1024*1024)
        val stream=context.contentResolver.openOutputStream(uri,"wt") ?: error("Cannot open destination")
        stream.use{it.write(bytes)}
    }
    fun recovery(raw:String){
        val file=AtomicFile(File(context.filesDir,"before-import.json"))
        PrivateStorage.write(file,raw.toByteArray(Charsets.UTF_8),MAX_BYTES)
    }
    fun recoveryText():String=decodeUtf8(PrivateStorage.read(AtomicFile(File(context.filesDir,"before-import.json")),MAX_BYTES))
}
