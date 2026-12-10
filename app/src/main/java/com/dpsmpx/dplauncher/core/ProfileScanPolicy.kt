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
    /** Keep personal cached entries during non-authoritative scans; secondary data is fail-closed. */
    fun <T> merge(scanned:Map<String,T>,previous:Map<String,T>,personal:ProfileScanState,unavailable:Set<String>):Map<String,T>{
        val retained=if(personal==ProfileScanState.READY)emptyMap() else previous.filterKeys{it.startsWith(ProfileIdentity.PERSONAL)}
        return (retained+scanned).filterKeys{it !in unavailable}
    }
    fun mayLaunch(secondary:Boolean,optedIn:Boolean,visible:Boolean,ready:Boolean)=visible&&ready&&(!secondary||optedIn)
}
