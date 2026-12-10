// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** Owning-thread-only, access-ordered cache for immutable derived snapshots.
 * Limit references as well as keys. Oversize values are returned by callers
 * but never retained here; no partial or truncated projection is published. */
internal class ProjectionCache<K,V>(
    private val maxKeys:Int,private val maxWeight:Int,private val weigh:(V)->Int
){
    init{require(maxKeys>0&&maxWeight>0)}
    private data class Item<V>(val value:V,val weight:Int)
    private val entries=LinkedHashMap<K,Item<V>>(16,0.75f,true)
    var weight=0
        private set
    fun get(key:K):V?=entries[key]?.value
    fun put(key:K,value:V){
        val size=weigh(value)
        require(size>=0)
        entries.remove(key)?.let{weight-=it.weight}
        if(size>maxWeight)return
        while(entries.size>=maxKeys||weight>maxWeight-size){
            val it=entries.entries.iterator()
            weight-=it.next().value.weight
            it.remove()
        }
        entries[key]=Item(value,size)
        weight+=size
    }
    fun removeWhere(predicate:(K)->Boolean){
        val it=entries.entries.iterator()
        while(it.hasNext()){
            val entry=it.next()
            if(predicate(entry.key)){weight-=entry.value.weight;it.remove()}
        }
    }
    fun clear(){entries.clear();weight=0}
}
