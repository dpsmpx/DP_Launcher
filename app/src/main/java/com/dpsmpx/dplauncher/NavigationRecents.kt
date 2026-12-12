// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.Intent
import android.graphics.drawable.Drawable
import com.dpsmpx.dplauncher.core.RecentRanking

/** Explicit opt-in; queried only when the carousel gesture is recognized, never stored or sent to network. */
internal class NavigationRecents(private val context:Context){
    data class Card(val packageName:String,val label:String,val icon:Drawable,val intent:Intent)
    fun allowed()=SystemUsage(context).allowed()
    private fun launchable(pm:PackageManager,pkg:String):Intent?{
        val intent=pm.getLaunchIntentForPackage(pkg) ?: return null
        val component=intent.component ?: return null
        if(component.packageName!=pkg)return null
        val info=pm.getActivityInfo(component,0)
        if(!info.enabled||!info.exported||!info.applicationInfo.enabled)return null
        if(info.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_SUSPENDED != 0)return null
        return intent
    }
    fun load():List<Card>{
        if(!allowed())return emptyList()
        val end=System.currentTimeMillis()
        val events=context.getSystemService(UsageStatsManager::class.java).queryEvents(end-24L*60*60*1000,end) ?: return emptyList()
        val ranking=RecentRanking(context.packageName,end-24L*60*60*1000,end)
        val event=UsageEvents.Event()
        var count=0
        while(events.hasNextEvent()){
            if(Thread.currentThread().isInterrupted||++count>RecentRanking.MAX_EVENTS)return emptyList()
            if(!events.getNextEvent(event))break
            if(event.eventType==UsageEvents.Event.MOVE_TO_FOREGROUND)ranking.accept(event.packageName,event.timeStamp)
        }
        if(!allowed()||Thread.currentThread().isInterrupted)return emptyList()
        val pm=context.packageManager
        val cards=ranking.ranked().asSequence().takeWhile{!Thread.currentThread().isInterrupted}.mapNotNull{pkg->
                runCatching{
                    val intent=launchable(pm,pkg) ?: return@runCatching null
                    val info=pm.getApplicationInfo(pkg,0)
                    if(!info.enabled)return@runCatching null
                    Card(pkg,pm.getApplicationLabel(info).toString().ifBlank{pkg},pm.getApplicationIcon(info),intent)
                }.getOrNull()
            }.take(RecentRanking.MAX_CARDS).toList()
        return if(allowed()&&!Thread.currentThread().isInterrupted)cards else emptyList()
    }
    fun open(card:Card):Boolean{
        if(!allowed())return false
        return runCatching{
            val fresh=launchable(context.packageManager,card.packageName) ?: return false
            if(!RecentRanking.sameLaunchTarget(card.packageName,card.intent.component?.flattenToString(),fresh.component?.flattenToString()))return false
            if(!allowed()||Thread.currentThread().isInterrupted)return false
            context.startActivity(fresh.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));true
        }.getOrDefault(false)
    }
}
