// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.pm.ApplicationInfo
import com.dpsmpx.dplauncher.core.CatalogItem

/** Fresh scan-local metadata; never cache labels across profiles, scans or locales.
 * Use Android's application category only when the offline lookup has no match.
 * Timing is opt-in for startup; no per-app clock reads on ordinary refreshes.
 */
internal object CatalogMetadataProjection{
    data class Detail(val apps:Int,val platformFallbackApps:Int,val labelFailures:Int,
        val labelNs:Long,val groupNs:Long,val labelCpuNs:Long?=null)
    fun interface CpuClock { fun readNs():Long }
    data class Result(val items:List<CatalogItem>,val detail:Detail?)

    fun <T> project(apps:Map<String,List<T>>,matches:Map<String,OfflineCategory>,
        labels:CatalogCategoryLabels,packageName:(T)->String,readLabel:(T)->String,
        platformCategory:(T)->Int,checkpoint:()->Unit,measure:Boolean,
        now:()->Long=System::nanoTime,cpu:CpuClock?=null):Result{
        val items=ArrayList<CatalogItem>(apps.size)
        var fallbacks=0
        var failures=0
        var labelNs=0L
        var groupNs=0L
        var labelCpuNs=0L
        var cpuValid=measure&&cpu!=null&&apps.isNotEmpty()
        for((id,activities) in apps){
            checkpoint()
            check(!Thread.currentThread().isInterrupted)
            val info=activities.first()
            val pkg=packageName(info)
            val beforeCpu=if(cpuValid)cpu!!.readNs() else -1L
            val start=if(measure)now() else 0L
            val label=try{readLabel(info)}catch(e:Exception){
                if(measure)failures++
                pkg
            }
            val middle=if(measure)now() else 0L
            if(cpuValid){
                val afterCpu=cpu!!.readNs()
                if(beforeCpu<0||afterCpu<beforeCpu)cpuValid=false
                else labelCpuNs+=afterCpu-beforeCpu
            }
            val found=matches[pkg]
            val group=if(found!=null)labels.group(found,ApplicationInfo.CATEGORY_UNDEFINED)
                else{
                    if(measure)fallbacks++
                    labels.group(null,platformCategory(info))
                }
            if(measure){
                labelNs+=(middle-start).coerceAtLeast(0)
                groupNs+=(now()-middle).coerceAtLeast(0)
            }
            items.add(CatalogItem(id,label,group?.second,group?.first))
        }
        checkpoint()
        return Result(items,if(measure)Detail(items.size,fallbacks,failures,labelNs,groupNs,
            if(cpuValid)labelCpuNs else null)else null)
    }
}
