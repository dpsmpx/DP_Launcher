// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

enum class DockMode { MANUAL, RECENT, FREQUENT }
enum class BadgeMode { OFF, DOT, COUNT }
object DockPolicy {
    fun entries(w:Workspace,mode:DockMode,ids:List<String>,stats:Map<String,LaunchStat>,capacity:Int):List<Entry>{
        val available=w.snapshot().filter{w.visible(it)&&it.kind!=Kind.FOLDER&&!w.isArchived(it.id)}
        val n=capacity.coerceIn(0,12)
        return when(mode){
            DockMode.MANUAL->{val byId=available.associateBy{it.id};ids.distinct().mapNotNull{byId[it]}.take(n)}
            DockMode.RECENT->UsageRanking.rank(available,stats,false,n)
            DockMode.FREQUENT->UsageRanking.rank(available,stats,true,n)
        }
    }
    fun badge(count:Int,mode:BadgeMode):String?=when{
        count<=0||mode==BadgeMode.OFF->null
        mode==BadgeMode.DOT->""
        count>99->"99+"
        else->count.toString()
    }
}
