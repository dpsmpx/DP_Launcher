// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

/** Process-local cache of immutable database results, including confirmed misses.
 * SQL runs outside the cache monitor; exceptions never become cached misses.
 */
internal class OfflineCategoryCache(private val capacity:Int=2048){
    init{require(capacity>0)}
    private val values=object:LinkedHashMap<String,OfflineCategory?>(128,0.75f,true){
        override fun removeEldestEntry(eldest:MutableMap.MutableEntry<String,OfflineCategory?>?)=size>capacity
    }
    // Categories are immutable value objects. Many package IDs share the
    // same category and translations; reuse the whole value (not only key).
    // The small pool is scoped to the cache generation and bounded even
    // when a custom database contains many distinct category values.
    private val poolCapacity=minOf(64,capacity)
    private val categories=object:LinkedHashMap<OfflineCategory,OfflineCategory>(16,0.75f,true){
        override fun removeEldestEntry(eldest:MutableMap.MutableEntry<OfflineCategory,OfflineCategory>?)=size>poolCapacity
    }
    private fun canonical(value:OfflineCategory?):OfflineCategory?=
        value?.let{categories.getOrPut(it){it}}
    private var generation=0L
    fun find(key:String,read:()->OfflineCategory?):OfflineCategory?{
        val before=synchronized(this){
            if(values.containsKey(key))return values[key]
            generation
        }
        val value=read()
        return synchronized(this){
            if(generation!=before)value
            else canonical(value).also{values[key]=it}
        }
    }
    /** One immutable lookup batch. Confirmed misses are stored as null, but a
     * failed reader must not publish any of its pending keys. */
    fun findBatch(keys:List<String>,read:(List<String>)->Map<String,OfflineCategory>):Map<String,OfflineCategory>{
        require(keys.size<=128&&keys.size==keys.toSet().size)
        // Most installed-package batches may be confirmed misses. Only
        // allocate result/pending collections when actually needed.
        var hits:LinkedHashMap<String,OfflineCategory>?=null
        var pending:ArrayList<String>?=null
        fun hit(key:String,value:OfflineCategory){
            val result=hits?:LinkedHashMap<String,OfflineCategory>().also{hits=it}
            result[key]=value
        }
        val before=synchronized(this){
            for(key in keys){
                if(values.containsKey(key))values[key]?.let{hit(key,it)}
                else{
                    val missing=pending?:ArrayList<String>().also{pending=it}
                    missing.add(key)
                }
            }
            generation
        }
        val missing=pending?:return hits?:emptyMap()
        val found=read(missing)
        synchronized(this){
            for(key in missing){
                val value=if(generation==before)canonical(found[key]).also{values[key]=it}else found[key]
                if(value!=null)hit(key,value)
            }
        }
        return hits?:emptyMap()
    }
    @Synchronized fun clear(){values.clear();categories.clear();generation++}
    @Synchronized fun size()=values.size
    @Synchronized internal fun pooledCategoryCount()=categories.size
}
