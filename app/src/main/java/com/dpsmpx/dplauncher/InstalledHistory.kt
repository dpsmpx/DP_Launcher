// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import com.dpsmpx.dplauncher.core.*
import org.json.JSONArray
import org.json.JSONObject

/** Device-local last successful launch; no storage or network permissions. */
internal class InstalledHistory(private val context:Context){
    private val prefs=context.getSharedPreferences("installed_history",Context.MODE_PRIVATE)
    private fun read(prefix:String):ObservedVersion?=runCatching{
        ObservedVersion(prefs.getLong(prefix+"Code",0),prefs.getString(prefix+"Name","").orEmpty()).takeIf{it.valid()}
    }.getOrNull()
    fun state()=InstalledHistoryState(read("current"),read("previous"))
    fun observe(code:Long,name:String){
        val version=ObservedVersion(code,name)
        if(!version.valid())return
        val before=state()
        val after=before.observe(version)
        if(before==after)return
        prefs.edit().apply{
            putLong("currentCode",version.code);putString("currentName",version.name)
            val previous=after.previous
            if(previous==null){remove("previousCode");remove("previousName")}
            else{putLong("previousCode",previous.code);putString("previousName",previous.name)}
        }.apply()
    }
    data class Bundle(val notes:List<ReleaseNote>,val floor:Long?)
    fun bundled(code:Long,version:String):Bundle=runCatching{
        val raw=context.assets.open("release-notes.json").use{String(PrivateStorage.readBounded(it,512*1024),Charsets.UTF_8)}
        val all=JSONArray(raw)
        require(all.length() in 1..512)
        val eligible=(0 until all.length()).map{all.getJSONObject(it)}.filter{
            (UpdatePolicy.integer(it.opt("code")) ?: error("Invalid code"))<=code
        }
        val tail=eligible.takeLast(ReleaseHistory.MAX_ENTRIES)
        val floor=if(eligible.size>tail.size)UpdatePolicy.integer(eligible[eligible.size-tail.size-1].opt("code")) else null
        val parsed=ReleaseNoteParser.parse(JSONObject().put("history",JSONArray(tail)),code,version)
        Bundle(parsed,ReleaseHistory.coverageFloor(parsed,floor))
    }.getOrDefault(Bundle(emptyList(),null))
}
