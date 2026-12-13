// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.SharedPreferences
import com.dpsmpx.dplauncher.core.*
import org.json.JSONObject

/** Main-thread owned local usage and observation preferences. System Usage Access is separate. */
internal class LauncherUsageStore(private val prefs:SharedPreferences,private val clock:()->Long=System::currentTimeMillis){
    private val localStatsPreference=RawPreferenceSnapshot<Map<String,LaunchStat>>()
    private val observedPreference=RawPreferenceSnapshot<Map<String,Long>>()
    fun clearCaches(){localStatsPreference.clear();observedPreference.clear()}
    fun localStats():Map<String,LaunchStat> =
        localStatsPreference.get(prefs.getString("launchStats","{}") ?: "{}"){raw->
            val json=runCatching{JSONObject(raw)}.getOrDefault(JSONObject())
            java.util.Collections.unmodifiableMap(json.keys().asSequence().mapNotNull{key->
                json.optJSONObject(key)?.let{
                    val count=it.optLong("count");val last=it.optLong("last")
                    if(key.isNotBlank()&&count>0&&last>0)key to LaunchStat(count,last) else null
                }
            }.toMap())
        }
    fun recordLaunch(id:String){
        val old=localStats().toMutableMap();val stat=old[id]
        val now=clock()
        if(now<=0)return
        val count=(stat?.count ?: 0L).coerceIn(0L,Long.MAX_VALUE-1)+1
        old[id]=LaunchStat(count,maxOf(stat?.last ?: 0L,now))
        val json=JSONObject();old.forEach{(key,value)->json.put(key,JSONObject().put("count",value.count).put("last",value.last))}
        val raw=json.toString()
        prefs.edit().putString("launchStats",raw).apply()
        localStatsPreference.get(raw){java.util.Collections.unmodifiableMap(old)}
    }
    fun observed():Map<String,Long>{
        return observedPreference.get(prefs.getString("observed","{}") ?: "{}"){raw->
            val data=runCatching{JSONObject(raw)}.getOrDefault(JSONObject())
            data.keys().asSequence().associateWith{data.optLong(it)}
        }
    }
    fun recordObserved(ids:Set<String>){
        val old=observed()
        if(old.keys==ids)return
        val now=clock()
        val next=ids.associateWith{old[it] ?: now}
        val data=JSONObject();next.forEach{(id,t)->data.put(id,t)}
        val raw=data.toString()
        prefs.edit().putString("observed",raw).apply()
        observedPreference.get(raw){next}
    }
}
