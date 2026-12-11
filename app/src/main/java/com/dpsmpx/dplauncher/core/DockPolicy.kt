// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

enum class DockMode { MANUAL, RECENT, FREQUENT }
enum class BadgeMode { OFF, DOT, COUNT }
object DockPolicy {
    fun entries(w:Workspace,mode:DockMode,ids:List<String>,stats:Map<String,LaunchStat>,capacity:Int):List<Entry>{
        val n=capacity.coerceIn(0,12)
        if(n==0)return emptyList()
        fun available(e:Entry)=w.visible(e)&&e.kind!=Kind.FOLDER&&e.parent!=Workspace.ARCHIVE
        return when(mode){
            DockMode.MANUAL->ids.asSequence().distinct().mapNotNull(w::get).filter(::available).take(n).toList()
            DockMode.RECENT,DockMode.FREQUENT->UsageRanking.rank(w.snapshot().asSequence().filter(::available),stats,mode==DockMode.FREQUENT,n)
        }
    }
    private val badgeLabels=Array(100){it.toString()}
    fun badge(count:Int,mode:BadgeMode):String?=when{
        count<=0||mode==BadgeMode.OFF->null
        mode==BadgeMode.DOT->""
        count>99->"99+"
        else->badgeLabels[count]
    }
}
