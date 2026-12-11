// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import org.json.JSONObject
import java.security.MessageDigest
import com.dpsmpx.dplauncher.core.PhoneHit
import com.dpsmpx.dplauncher.core.SearchSources

/** Device-local explicit exclusions. Never mutate the workspace or export contact/query data. */
internal class SearchHidden(context:Context){
    private val prefs=context.getSharedPreferences("search_hidden_results",Context.MODE_PRIVATE)
    private val snapshot=com.dpsmpx.dplauncher.core.RawPreferenceSnapshot<Map<String,String>>()
    private var exclusionOwner:Map<String,String>?=null
    private var exclusionSnapshot:com.dpsmpx.dplauncher.core.SearchExclusions?=null
    fun exclusions():com.dpsmpx.dplauncher.core.SearchExclusions{
        val current=entries()
        if(current===exclusionOwner)exclusionSnapshot?.let{return it}
        return com.dpsmpx.dplauncher.core.SearchExclusions(current.keys).also{
            exclusionOwner=current;exclusionSnapshot=it
        }
    }
    fun clearCache(){snapshot.clear();exclusionOwner=null;exclusionSnapshot=null}
    fun entries():Map<String,String> =
        snapshot.get(prefs.getString("items","{}").orEmpty()){raw->
            val data=runCatching{JSONObject(raw)}.getOrDefault(JSONObject())
            java.util.Collections.unmodifiableMap(data.keys().asSequence().filterNot{it.startsWith("app:folder:")||it.startsWith("app:system:")}.take(LIMIT).mapNotNull{key->
                val label=data.opt(key) as? String
                if(key.length<=1024&&label!=null)key to label else null
            }.toMap())
        }
    fun hide(key:String,label:String):Boolean{
        if(key.length>1024||key.startsWith("app:folder:")||key.startsWith("app:system:"))return false
        val before=entries()
        val title=label.take(256)
        if(before[key]==title)return true
        if(key !in before&&before.size>=LIMIT)return false
        val next=before.toMutableMap()
        next[key]=title
        write(next);return true
    }
    fun restore(key:String)=restoreAll(setOf(key))
    fun restoreAll(keys:Set<String>){
        val before=entries()
        if(keys.none{it in before})return
        val next=before.toMutableMap();keys.forEach{next.remove(it)};write(next)
    }
    fun clear(){prefs.edit().remove("items").apply();clearCache()}
    private fun write(next:Map<String,String>){
        val raw=JSONObject(next).toString()
        prefs.edit().putString("items",raw).apply()
        snapshot.get(raw){java.util.Collections.unmodifiableMap(LinkedHashMap(next))}
    }
    companion object{
        const val LIMIT=2000
        fun filtered(items:Map<String,String>,query:String,category:String):List<Map.Entry<String,String>>{
            val normalized=com.dpsmpx.dplauncher.core.SearchMatcher.normalize(query)
            return items.entries.asSequence().filter{category.isEmpty()||it.key.startsWith(category)}
                .map{it to com.dpsmpx.dplauncher.core.SearchMatcher.normalize(it.value)}
                .filter{normalized in it.second}.sortedWith(compareBy({it.second},{it.first.key})).map{it.first}.toList()
        }
        fun app(id:String)="app:"+id
        private fun digest(value:String):String=buildString(64){
            val hex="0123456789abcdef"
            for(byte in MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))){
                val n=byte.toInt() and 255;append(hex[n ushr 4]);append(hex[n and 15])
            }
        }
        fun contact(hit:PhoneHit)="contact:"+digest(hit.name+"\u0000"+(SearchSources.dialNumber(hit.number) ?: hit.number))
        fun history(query:String)="history:"+digest(query)
        fun web(url:String)="web:"+digest(url)
    }
}
