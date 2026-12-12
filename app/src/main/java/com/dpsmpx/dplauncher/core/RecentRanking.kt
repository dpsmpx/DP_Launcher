// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** In-memory, per-gesture foreground history; timestamps, not enumeration order, determine recency. */
internal class RecentRanking(private val self:String,private val from:Long,private val to:Long){
    private val latest=mutableMapOf<String,Long>()
    private var foreground:String?=null
    private var foregroundTime=Long.MIN_VALUE
    fun accept(pkg:String?,time:Long){
        if(pkg.isNullOrBlank()||time !in from..to)return
        latest[pkg]=maxOf(latest[pkg] ?: Long.MIN_VALUE,time)
        // Equal timestamps have no reliable temporal order. Use a stable
        // package tie-break rather than depending on provider enumeration.
        if(time>foregroundTime||(time==foregroundTime&&pkg<(foreground ?: pkg))){foregroundTime=time;foreground=pkg}
    }
    fun ranked():List<String> = latest.entries.asSequence()
        .filter{it.key!=self&&it.key!=foreground}
        .sortedWith(compareByDescending<Map.Entry<String,Long>>{it.value}.thenBy{it.key})
        .map{it.key}.toList()
    companion object{
        fun sameLaunchTarget(pkg:String,shown:String?,fresh:String?):Boolean =
            !shown.isNullOrBlank()&&shown==fresh&&shown.substringBefore('/')==pkg&&shown.substringAfter('/',"").isNotBlank()
        // PackageManager COMPONENT_ENABLED_STATE_* values; unknown states fail closed.
        // Explicit enable overrides a disabled manifest; every disabled state wins.
        fun effectiveEnabled(manifest:Boolean,setting:Int):Boolean=when(setting){
            0->manifest
            1->true
            else->false
        }
        fun launchAllowed(appEnabled:Boolean,activityEnabled:Boolean,exported:Boolean,
            suspended:Boolean,permitted:Boolean):Boolean=
            appEnabled&&activityEnabled&&exported&&!suspended&&permitted
        const val MAX_EVENTS=50000
        const val MAX_CARDS=12
    }
}
