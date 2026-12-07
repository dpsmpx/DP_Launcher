// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import com.dpsmpx.dplauncher.core.LaunchStat
import com.dpsmpx.dplauncher.core.UnusedPolicy

class SystemUsage(private val context:Context) {
    fun allowed():Boolean=runCatching{
        val ops=context.getSystemService(AppOpsManager::class.java)
        ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,Process.myUid(),context.packageName)==AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)
    // Only on a worker; no continuous polling, no external transmission.
    fun read(ids:Set<String>,days:Int=30):Map<String,LaunchStat>{
        if(!allowed())return emptyMap()
        val end=System.currentTimeMillis()
        val service=context.getSystemService(UsageStatsManager::class.java)
        val events=service.queryEvents(end-days.coerceIn(1,90)*UnusedPolicy.DAY_MS,end) ?: return emptyMap()
        val result=mutableMapOf<String,LaunchStat>()
        val event=UsageEvents.Event()
        var lastPackage:String?=null
        while(events.hasNextEvent()){
            if(!events.getNextEvent(event))break
            if(event.eventType!=UsageEvents.Event.ACTIVITY_RESUMED)continue
            val id="app:"+event.packageName
            if(id in ids){
                val old=result[id]
                val count=(old?.count ?: 0)+if(lastPackage==event.packageName)0 else 1
                result[id]=LaunchStat(count.coerceAtLeast(1),maxOf(old?.last ?: 0,event.timeStamp))
            }
            lastPackage=event.packageName
        }
        return result
    }
}
