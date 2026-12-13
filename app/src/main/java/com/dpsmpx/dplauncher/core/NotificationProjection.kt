// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** No retained service state. Stable top-eight ranking with bounded storage,
 * while badge and visible counts still cover every eligible notification. */
internal data class NotificationProjection<T:Any>(val counts:Map<String,Int>,val visibleCount:Int,val recent:List<T>){
    companion object{
        fun <T:Any> collect(items:Sequence<T>,badges:Boolean,wallpaper:Boolean,
            eligible:(T)->Boolean,packageName:(T)->String,visible:(T)->Boolean,timestamp:(T)->Long):NotificationProjection<T>{
            if(!badges&&!wallpaper)return NotificationProjection(emptyMap(),0,emptyList())
            data class Ranked<T>(val item:T,val time:Long,val position:Long)
            val counts=linkedMapOf<String,Int>()
            var visibleCount=0
            val ranked=items.filter(eligible).mapNotNull{item->
                if(badges){
                    val key="app:"+packageName(item)
                    counts[key]=(counts[key] ?: 0)+1
                }
                if(wallpaper&&visible(item)){
                    val position=visibleCount++.toLong()
                    Ranked(item,timestamp(item),position)
                }else null
            }
            val recent=BoundedSearchRanking.first(ranked,8,
                compareByDescending<Ranked<T>>{it.time}.thenBy{it.position}).map{it.item}
            return NotificationProjection(counts,visibleCount,recent)
        }
    }
}

/** Only the connected, explicitly opted-in listener may read active notifications. */
internal data class NotificationReadOptions(val badges:Boolean=false,val wallpaper:Boolean=false){
    val active get()=badges||wallpaper
    companion object{
        fun resolve(connected:Boolean,granted:Boolean,badgeMode:String?,wallpaper:Boolean)=
            if(connected&&granted)NotificationReadOptions(
                badgeMode==BadgeMode.DOT.name||badgeMode==BadgeMode.COUNT.name,wallpaper)
            else NotificationReadOptions()
    }
}

/** Main-thread ownership: a late disconnect of a replaced service must not
 * clear the current service's data or authorize a stale callback. */
internal class NotificationSession<T:Any>{
    var owner:T?=null
        private set
    fun connect(value:T){owner=value}
    fun owns(value:T)=owner===value
    fun disconnect(value:T):Boolean{
        if(!owns(value))return false
        owner=null
        return true
    }
}
