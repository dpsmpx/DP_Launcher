// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.util.AtomicFile
import com.dpsmpx.dplauncher.core.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class WorkspaceStore(context: Context) {
    companion object { val IO_LOCK=Any(); const val MAX_BYTES=8*1024*1024 }
    private val file=AtomicFile(File(context.filesDir,"workspace.json"))
    private fun decodePanel(value:JSONObject?)=value?.let{
        FolderPanel(it.getInt("columns"),it.getInt("rows"),
            it.optString("firstId","").takeIf{v->v.isNotEmpty()},it.optInt("firstIndex"),it.optInt("offsetDp"))
            .also{panel->require(panel.valid())}
    }
    private fun encodePanel(panel:FolderPanel)=JSONObject().put("columns",panel.columns).put("rows",panel.rows)
        .put("firstId",panel.firstId ?: "").put("firstIndex",panel.firstIndex).put("offsetDp",panel.offsetDp)
    private fun decodeOpenStyle(value:JSONObject?)=value?.let{
        val color=it.get("color");val opacity=it.get("opacity");val outline=it.get("outline")
        require(color is Int&&opacity is Int&&outline is Boolean)
        FolderOpenStyle(color,opacity,outline).also{style->require(style.valid())}
    }
    private fun encodeOpenStyle(style:FolderOpenStyle)=JSONObject().put("color",style.color)
        .put("opacity",style.opacity).put("outline",style.outline)
    private fun decode(it:JSONObject)=Entry(it.getString("id"),Kind.valueOf(it.getString("kind")),it.getString("label"),
        it.getString("parent"),it.getInt("portrait"),it.getInt("landscape"),it.optInt("folderColor",0xff80cbc4.toInt()),
        it.optString("folderIcon","").takeIf{v->v.isNotEmpty()},it.optString("payload","").takeIf{v->v.isNotEmpty()},
        it.optString("publisher","").takeIf{v->v.isNotEmpty()},
        if(it.has("folderModes")&&!it.isNull("folderModes"))it.getInt("folderModes")else null,it.optBoolean("unopened",false),it.optString("folderSymbol","").takeIf{v->v.isNotEmpty()},
        decodePanel(it.optJSONObject("portraitPanel")),decodePanel(it.optJSONObject("landscapePanel")),
        if(it.has("openStyle")&&!it.isNull("openStyle"))decodeOpenStyle(it.getJSONObject("openStyle"))else null)
    private fun encode(it:Entry)=JSONObject().put("id",it.id).put("kind",it.kind.name)
        .put("label",it.label).put("parent",it.parent).put("portrait",it.portrait).put("landscape",it.landscape)
        .put("folderColor",it.folderColor).put("folderIcon",it.folderIcon ?: "").put("payload",it.payload ?: "").put("publisher",it.publisher ?: "").apply{if(it.folderModes!=null)put("folderModes",it.folderModes);if(it.unopened)put("unopened",true);if(it.folderSymbol!=null)put("folderSymbol",it.folderSymbol);it.portraitPanel?.let{panel->put("portraitPanel",encodePanel(panel))};it.landscapePanel?.let{panel->put("landscapePanel",encodePanel(panel))};it.openStyle?.let{style->put("openStyle",encodeOpenStyle(style))}}
    fun decodeWorkspace(raw:String):Workspace {
        val w=Workspace()
        val root=JSONObject(raw)
        require(root.getInt("schema")==1)
        val a=root.getJSONArray("entries");require(a.length()<=10000)
        val entries=(0 until a.length()).map { i -> decode(a.getJSONObject(i)) }
        require(w.restoreLegacy(entries,root.optBoolean("initialized")))
        w.showNew=root.optBoolean("showNew",true); w.locked=root.optBoolean("locked")
        w.restoreReinstalled=root.optBoolean("restoreReinstalled",true)
        root.optJSONArray("removed")?.let{arr->require(arr.length()<=4000);w.restoreRemoved((0 until arr.length()).map{i->decode(arr.getJSONObject(i))})}
        w.includeHidden=root.optBoolean("includeHidden"); w.collision=Collision.valueOf(root.optString("collision","SWAP"))
        return w
    }
    fun load():Workspace=synchronized(IO_LOCK){
        if(!PrivateStorage.committed(file))return@synchronized Workspace()
        try{
            val w=decodeWorkspace(BackupDocuments.decodeUtf8(PrivateStorage.read(file,MAX_BYTES)))
            if(w.legacyFoldersMigrated)save(w)
            w
        }
        catch(e:Exception){throw IllegalStateException("Workspace recovery required",e)}
    }
    fun encodeWorkspace(w: Workspace):String {
        val root=JSONObject().put("schema",1).put("initialized",w.initialized).put("showNew",w.showNew)
            .put("locked",w.locked).put("includeHidden",w.includeHidden).put("collision",w.collision.name)
        val a=JSONArray()
        w.snapshot().forEach { a.put(encode(it)) }
        val removed=JSONArray();w.removedSnapshot().forEach{removed.put(encode(it))}
        root.put("entries",a).put("removed",removed).put("restoreReinstalled",w.restoreReinstalled)
        return root.toString()
    }
    fun save(w:Workspace)=synchronized(IO_LOCK){
        // Reject out-of-range snapshots before allocating their JSON encoding.
        require(w.snapshot().size<=10000&&w.removedSnapshot().size<=4000)
        val raw=encodeWorkspace(w)
        PrivateStorage.write(file,raw.toByteArray(Charsets.UTF_8),MAX_BYTES)
    }
}
