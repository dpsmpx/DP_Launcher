// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

internal enum class ProfileScanState{READY, EMPTY, QUIET, LOCKED, UNAVAILABLE}
internal data class ProfileScanSummary(val personal:ProfileScanState=ProfileScanState.UNAVAILABLE,
    val secondaryEnabled:Boolean=false,val enumerationFailed:Boolean=false,
    val secondary:List<ProfileScanState> = emptyList()){
    val readyCount get()=secondary.count{it==ProfileScanState.READY||it==ProfileScanState.EMPTY}
    val pausedCount get()=secondary.count{it==ProfileScanState.QUIET||it==ProfileScanState.LOCKED}
    val unavailableCount get()=secondary.count{it==ProfileScanState.UNAVAILABLE}
}
internal object ProfileScanPolicy{
    fun isReady(state:ProfileScanState)=state==ProfileScanState.READY||state==ProfileScanState.EMPTY
    /** Only an already scanned, unchanged, still visible and unlocked scope can be published. */
    fun revalidated(before:ProfileScanState,live:ProfileScanState,expectedScope:String?,liveScope:String?):ProfileScanState=when{
        !isReady(before)->before
        live!=ProfileScanState.READY->live
        expectedScope==null||expectedScope!=liveScope->ProfileScanState.UNAVAILABLE
        else->before
    }
    fun <T> withoutScopes(apps:Map<String,T>,rejected:Set<String>):Map<String,T>{
        if(rejected.isEmpty())return apps
        return apps.filterKeys{id->!ProfileIdentity.secondary(id)||rejected.none{scope->id.startsWith(scope)}}
    }
    /** Keep personal cached entries during non-authoritative scans; secondary data is fail-closed. */
    fun <T> merge(scanned:Map<String,T>,previous:Map<String,T>,personal:ProfileScanState,unavailable:Set<String>):Map<String,T>{
        val merged=LinkedHashMap<String,T>()
        if(personal!=ProfileScanState.READY)for((id,value) in previous){
            if(id.startsWith(ProfileIdentity.PERSONAL)&&id !in unavailable)merged[id]=value
        }
        for((id,value) in scanned)if(id !in unavailable)merged[id]=value
        return merged
    }
    /** A component change can occur even if the package IDs remain identical. */
    fun <T:Any> changedKeys(previous:Map<String,T>,next:Map<String,T>,same:(T,T)->Boolean):Set<String>{
        val changed=linkedSetOf<String>()
        for((id,before) in previous){
            val after=next[id]
            if(after==null||!same(before,after))changed.add(id)
        }
        for(id in next.keys)if(id !in previous)changed.add(id)
        return changed
    }
    fun mayLaunch(secondary:Boolean,optedIn:Boolean,visible:Boolean,ready:Boolean)=visible&&ready&&(!secondary||optedIn)
}
