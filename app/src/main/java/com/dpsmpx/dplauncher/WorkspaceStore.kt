// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.util.AtomicFile
import com.dpsmpx.dplauncher.core.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class WorkspaceStore(context: Context) {
    private val file=AtomicFile(File(context.filesDir,"workspace.json"))
    fun load(): Workspace {
        val w=Workspace()
        try {
            val root=JSONObject(String(file.readFully(),Charsets.UTF_8))
            require(root.getInt("schema")==1)
            val a=root.getJSONArray("entries")
            val entries=(0 until a.length()).map { i -> a.getJSONObject(i).let {
                Entry(it.getString("id"),Kind.valueOf(it.getString("kind")),it.getString("label"),
                    it.getString("parent"),it.getInt("portrait"),it.getInt("landscape"),it.optInt("folderColor",0xff80cbc4.toInt()),it.optString("folderIcon","").takeIf{v->v.isNotEmpty()})
            } }
            require(w.restore(entries,root.optBoolean("initialized")))
            w.showNew=root.optBoolean("showNew",true); w.locked=root.optBoolean("locked")
            w.includeHidden=root.optBoolean("includeHidden"); w.collision=Collision.valueOf(root.optString("collision","SWAP"))
        } catch (_: java.io.FileNotFoundException) {
        } catch (e: Exception) {
            // Fail closed: never silently replace a corrupted workspace.
            throw IllegalStateException("Workspace recovery required",e)
        }
        return w
    }
    fun save(w: Workspace) {
        val root=JSONObject().put("schema",1).put("initialized",w.initialized).put("showNew",w.showNew)
            .put("locked",w.locked).put("includeHidden",w.includeHidden).put("collision",w.collision.name)
        val a=JSONArray()
        w.snapshot().forEach { a.put(JSONObject().put("id",it.id).put("kind",it.kind.name)
            .put("label",it.label).put("parent",it.parent).put("portrait",it.portrait).put("landscape",it.landscape).put("folderColor",it.folderColor).put("folderIcon",it.folderIcon ?: "")) }
        root.put("entries",a)
        val stream=file.startWrite()
        try { stream.write(root.toString().toByteArray(Charsets.UTF_8)); file.finishWrite(stream) }
        catch(e:Exception) { file.failWrite(stream); throw e }
    }
}
