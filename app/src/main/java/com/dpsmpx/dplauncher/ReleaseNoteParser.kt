// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import com.dpsmpx.dplauncher.core.ReleaseNote
import com.dpsmpx.dplauncher.core.ReleaseHistory
import com.dpsmpx.dplauncher.core.UpdatePolicy
import org.json.JSONArray
import org.json.JSONObject

internal object ReleaseNoteParser{
    fun parse(metadata:JSONObject,target:Long,version:String):List<ReleaseNote> = runCatching{
        val array=metadata.optJSONArray("history") ?: return emptyList()
        require(array.length() in 1..ReleaseHistory.MAX_ENTRIES)
        val notes=(0 until array.length()).map{i->
            val row=array.getJSONObject(i)
            fun lines(key:String):List<String>{
                val a=row.getJSONArray(key)
                require(a.length() in 1..ReleaseHistory.MAX_LINES)
                return (0 until a.length()).map{a.get(it) as? String ?: error("Invalid note")}
            }
            ReleaseNote(UpdatePolicy.integer(row.opt("code")) ?: error("Invalid note code"),
                row.get("version") as? String ?: error("Invalid note version"),lines("en"),lines("ru"))
        }
        require(notes.all{ReleaseHistory.valid(it)&&it.code<=target}&&notes.zipWithNext().all{(a,b)->a.code<b.code}&&notes.last().code==target&&notes.last().version==version)
        notes
    }.getOrDefault(emptyList())
}
