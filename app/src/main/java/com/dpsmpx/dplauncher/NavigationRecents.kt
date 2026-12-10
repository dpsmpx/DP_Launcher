// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable

/** Explicit opt-in; queried only on a bottom touch, never stored or sent to network. */
internal class NavigationRecents(private val context:Context){
    data class Card(val packageName:String,val label:String,val icon:Drawable,val intent:Intent)
    fun allowed()=SystemUsage(context).allowed()
    fun load():List<Card>{
        if(!allowed())return emptyList()
        val end=System.currentTimeMillis()
        val events=context.getSystemService(UsageStatsManager::class.java).queryEvents(end-24L*60*60*1000,end) ?: return emptyList()
        val latest=linkedMapOf<String,Long>()
        val event=UsageEvents.Event()
        var foreground:String?=null
        while(events.hasNextEvent()){
            if(Thread.currentThread().isInterrupted)return emptyList()
            if(!events.getNextEvent(event))break
            if(event.eventType!=UsageEvents.Event.MOVE_TO_FOREGROUND)continue
            val pkg=event.packageName ?: continue
            foreground=pkg
            latest[pkg]=event.timeStamp
        }
        val pm=context.packageManager
        return latest.entries.sortedByDescending{it.value}.asSequence()
            .filter{it.key!=foreground&&it.key!=context.packageName}.mapNotNull{(pkg,_)->
                runCatching{
                    val intent=pm.getLaunchIntentForPackage(pkg) ?: return@runCatching null
                    val info=pm.getApplicationInfo(pkg,0)
                    Card(pkg,pm.getApplicationLabel(info).toString(),pm.getApplicationIcon(info),intent)
                }.getOrNull()
            }.take(12).toList()
    }
    fun open(card:Card):Boolean{
        if(!allowed())return false
        return runCatching{context.startActivity(card.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));true}.getOrDefault(false)
    }
}
