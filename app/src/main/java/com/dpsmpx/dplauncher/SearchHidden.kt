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
    fun entries():Map<String,String>{
        val data=runCatching{JSONObject(prefs.getString("items","{}").orEmpty())}.getOrDefault(JSONObject())
        return data.keys().asSequence().filterNot{it.startsWith("app:folder:")||it.startsWith("app:system:")}.take(LIMIT).mapNotNull{key->
            val label=data.opt(key) as? String
            if(key.length<=1024&&label!=null)key to label else null
        }.toMap()
    }
    fun hide(key:String,label:String):Boolean{
        if(key.startsWith("app:folder:")||key.startsWith("app:system:"))return false
        val next=entries().toMutableMap()
        if(key !in next&&next.size>=LIMIT)return false
        next[key]=label.take(256)
        write(next);return true
    }
    fun restore(key:String)=restoreAll(setOf(key))
    fun restoreAll(keys:Set<String>){val next=entries().toMutableMap();keys.forEach{next.remove(it)};write(next)}
    fun clear(){prefs.edit().remove("items").apply()}
    private fun write(next:Map<String,String>){prefs.edit().putString("items",JSONObject(next).toString()).apply()}
    companion object{
        const val LIMIT=2000
        fun filtered(items:Map<String,String>,query:String,category:String):List<Map.Entry<String,String>>{
            val normalized=com.dpsmpx.dplauncher.core.SearchMatcher.normalize(query)
            return items.entries.filter{(category.isEmpty()||it.key.startsWith(category))&&com.dpsmpx.dplauncher.core.SearchMatcher.normalize(it.value).contains(normalized)}
                .sortedWith(compareBy({com.dpsmpx.dplauncher.core.SearchMatcher.normalize(it.value)},{it.key}))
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
