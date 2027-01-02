// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ApplicationInfo
import android.content.Intent
import android.graphics.drawable.Drawable
import com.dpsmpx.dplauncher.core.RecentRanking

/** Explicit opt-in; queried only when the carousel or switcher opens, never stored or sent to network. */
internal class NavigationRecents(private val context:Context){
    data class Card(val packageName:String,val label:String,val icon:Drawable,val intent:Intent)
    fun allowed()=SystemUsage(context).allowed()
    private data class LaunchTarget(val intent:Intent,val app:ApplicationInfo)
    private fun launchable(pm:PackageManager,pkg:String):LaunchTarget?{
        val intent=pm.getLaunchIntentForPackage(pkg) ?: return null
        val component=intent.component ?: return null
        if(component.packageName!=pkg)return null
        val info=pm.getActivityInfo(component,0)
        val app=info.applicationInfo
        if(info.packageName!=pkg||info.name!=component.className||app.packageName!=pkg)return null
        val appEnabled=RecentRanking.effectiveEnabled(app.enabled,pm.getApplicationEnabledSetting(pkg))
        val activityEnabled=RecentRanking.effectiveEnabled(info.enabled,pm.getComponentEnabledSetting(component))
        val permission=info.permission
        val permitted=permission.isNullOrEmpty()||context.checkSelfPermission(permission)==PackageManager.PERMISSION_GRANTED
        if(!RecentRanking.launchAllowed(appEnabled,activityEnabled,info.exported,
                app.flags and ApplicationInfo.FLAG_SUSPENDED != 0,permitted))return null
        return LaunchTarget(intent,app)
    }
    fun load():List<Card>{
        if(Thread.currentThread().isInterrupted||!allowed())return emptyList()
        val end=System.currentTimeMillis()
        val events=context.getSystemService(UsageStatsManager::class.java).queryEvents(end-24L*60*60*1000,end) ?: return emptyList()
        val ranking=RecentRanking(context.packageName,end-24L*60*60*1000,end)
        val event=UsageEvents.Event()
        var count=0
        while(events.hasNextEvent()){
            if(Thread.currentThread().isInterrupted||++count>RecentRanking.MAX_EVENTS)return emptyList()
            if(!events.getNextEvent(event))return emptyList()
            if(event.eventType==UsageEvents.Event.MOVE_TO_FOREGROUND)ranking.accept(event.packageName,event.timeStamp)
        }
        if(!allowed()||Thread.currentThread().isInterrupted)return emptyList()
        val pm=context.packageManager
        val cards=ranking.ranked().asSequence().takeWhile{!Thread.currentThread().isInterrupted}.mapNotNull{pkg->
                runCatching{
                    val target=launchable(pm,pkg) ?: return@runCatching null
                    Card(pkg,pm.getApplicationLabel(target.app).toString().ifBlank{pkg},pm.getApplicationIcon(target.app),target.intent)
                }.getOrNull()
            }.take(RecentRanking.MAX_CARDS).toList()
        return if(allowed()&&!Thread.currentThread().isInterrupted)cards else emptyList()
    }
    fun open(card:Card,floating:Boolean=false):Boolean{
        if(Thread.currentThread().isInterrupted||!allowed()||card.packageName==context.packageName)return false
        return runCatching{
            val fresh=launchable(context.packageManager,card.packageName)?.intent ?: return false
            if(!RecentRanking.sameLaunchTarget(card.packageName,card.intent.component?.flattenToString(),fresh.component?.flattenToString()))return false
            if(!allowed()||Thread.currentThread().isInterrupted)return false
            val options=if(floating)NavigationWindowActions.launchOptions(context) ?: return false else null
            context.startActivity(fresh.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),options);true
        }.getOrDefault(false)
    }
}
