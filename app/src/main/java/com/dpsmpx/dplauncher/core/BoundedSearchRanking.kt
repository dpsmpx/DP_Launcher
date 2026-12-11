// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** Retain only the best limit candidates; the caller provides a total order
 * including any stable tie-breaker. No truncation of nonempty search results. */
internal object BoundedSearchRanking{
    fun <T:Any> first(entries:Sequence<T>,limit:Int,order:Comparator<T>):List<T>{
        if(limit<=0)return emptyList()
        val heap=java.util.PriorityQueue<T>(minOf(limit,32),order.reversed())
        for(entry in entries){
            if(heap.size<limit)heap.add(entry)
            else if(order.compare(entry,heap.peek())<0){heap.poll();heap.add(entry)}
        }
        return heap.sortedWith(order)
    }
}
internal object EmptySearchRanking{
    fun alphabetical(entries:Sequence<Entry>,limit:Int):List<Entry>{
        data class Ranked(val entry:Entry,val name:String,val position:Int)
        val ranked=entries.mapIndexedNotNull{index,e->
            if(e.kind==Kind.FOLDER)null else Ranked(e,SearchMatcher.normalize(e.label),index)
        }
        return BoundedSearchRanking.first(ranked,limit,compareBy<Ranked>({it.name},{it.position})).map{it.entry}
    }
}
/** Immutable per-update view, safe to capture in a contact query. Do not
 * generate a potentially expensive exclusion key for an unused namespace. */
internal class SearchExclusions(keys:Set<String>){
    private val keys=HashSet(keys)
    private val namespaces=this.keys.mapTo(HashSet()){it.substringBefore(':')+":"}
    fun hasNamespace(namespace:String)=namespace in namespaces
    fun contains(namespace:String,key:()->String)=hasNamespace(namespace)&&key() in keys
}
