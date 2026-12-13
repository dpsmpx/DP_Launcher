// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import com.dpsmpx.dplauncher.core.LaunchStat
import com.dpsmpx.dplauncher.core.UnusedPolicy
import com.dpsmpx.dplauncher.core.UsageEventAccumulator

class SystemUsage(private val context:Context) {
    fun allowed():Boolean=runCatching{
        val ops=context.getSystemService(AppOpsManager::class.java)
        val mode=if(android.os.Build.VERSION.SDK_INT>=29)ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,Process.myUid(),context.packageName)
            else ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,Process.myUid(),context.packageName)
        mode==AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)
    // Only on a worker; no continuous polling, no external transmission.
    fun read(ids:Set<String>,days:Int=30):Map<String,LaunchStat>{
        if(ids.isEmpty()||Thread.currentThread().isInterrupted||!allowed())return emptyMap()
        val personal=ids.filterTo(hashSetOf()){it.startsWith("app:")&&it.length>4}
        if(personal.isEmpty())return emptyMap()
        val end=System.currentTimeMillis()
        if(end<=0)return emptyMap()
        val from=end-days.coerceIn(1,90)*UnusedPolicy.DAY_MS
        val service=context.getSystemService(UsageStatsManager::class.java)
        val events=service.queryEvents(from,end) ?: return emptyMap()
        val projection=UsageEventAccumulator(personal,from,end)
        val event=UsageEvents.Event()
        while(events.hasNextEvent()){
            if(Thread.currentThread().isInterrupted)return emptyMap()
            if(!events.getNextEvent(event))return emptyMap()
            // MOVE_TO_FOREGROUND has the same code on Android 8+.
            if(!projection.accept(event.packageName,event.timeStamp,
                    event.eventType==UsageEvents.Event.MOVE_TO_FOREGROUND))return emptyMap()
        }
        return if(Thread.currentThread().isInterrupted||!allowed())emptyMap()
            else projection.complete().orEmpty()
    }
}
