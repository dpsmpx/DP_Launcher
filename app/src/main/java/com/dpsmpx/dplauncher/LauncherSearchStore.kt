// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.SharedPreferences
import com.dpsmpx.dplauncher.core.*
import org.json.JSONArray
import org.json.JSONObject

/** Main-thread owned search history and alias projections. Retains the existing preference schema. */
internal class LauncherSearchStore(private val prefs:SharedPreferences){
    private val aliasesPreference=RawPreferenceSnapshot<Map<String,List<String>>>()
    private val historyPreference=RawPreferenceSnapshot<List<String>>()
    fun clearCaches(){aliasesPreference.clear();historyPreference.clear()}
    fun saveAliases(map:Map<String,List<String>>){
        val data=JSONObject();map.forEach{(id,a)->data.put(id,JSONArray(a))}
        prefs.edit().putString("aliases",data.toString()).apply()
    }
    fun aliases(raw:String=prefs.getString("aliases","{}").orEmpty()):Map<String,List<String>> =
        aliasesPreference.get(raw){value->
            val data=runCatching{JSONObject(value)}.getOrDefault(JSONObject())
            java.util.Collections.unmodifiableMap(data.keys().asSequence().filter{!it.startsWith("folder:")&&!it.startsWith("system:")}.associateWith{id->
                val a=data.optJSONArray(id) ?: JSONArray()
                java.util.Collections.unmodifiableList((0 until a.length()).map{a.optString(it)}.filter{it.isNotBlank()})
            })
        }
    fun history():List<String> =
        historyPreference.get(prefs.getString("history","[]") ?: "[]"){raw->
            val a=runCatching{JSONArray(raw)}.getOrDefault(JSONArray())
            java.util.Collections.unmodifiableList((0 until a.length()).map{a.optString(it)}.filter{it.isNotBlank()})
        }
    fun remember(q:String){if(q.isBlank())return
        val before=history()
        val next=(listOf(q)+before.filter{it!=q}).take(30)
        if(next==before)return
        val raw=JSONArray(next).toString()
        prefs.edit().putString("history",raw).apply()
        historyPreference.get(raw){java.util.Collections.unmodifiableList(next)}
    }
}
