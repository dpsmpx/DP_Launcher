// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** Main-thread owned projection. A worker captures a generation, never this mutable state. */
internal class UsageConsentState{
    private var generation=0L
    var snapshot:Map<String,LaunchStat> = emptyMap()
        private set
    fun capture()=generation
    fun invalidate(){
        generation++
        snapshot=emptyMap()
    }
    fun publish(epoch:Long,allowed:Boolean,result:Map<String,LaunchStat>){
        if(!allowed){invalidate();return}
        if(epoch!=generation)return
        // Preserve reference equality for the merged local/system statistics cache.
        if(snapshot!=result)snapshot=result.toMap()
    }
}
