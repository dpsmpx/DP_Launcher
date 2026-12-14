// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import com.dpsmpx.dplauncher.core.PerfSamples
import com.dpsmpx.dplauncher.core.ProfileScanState
import com.dpsmpx.dplauncher.core.ProfileScanSummary
import java.util.Locale

/** Read-only snapshots; HOME owns sampling, reset, scans and language mutation. */
internal data class CacheDiagnostic(val size:Int,val hits:Int,val misses:Int){
    companion object{
        fun from(size:Int,hits:Int,misses:Int,hitBaseline:Int,missBaseline:Int)=
            CacheDiagnostic(size,(hits-hitBaseline).coerceAtLeast(0),(misses-missBaseline).coerceAtLeast(0))
    }
}
internal data class CategoryDiagnostic(val packages:Int,val batches:Int,val singles:Int,val available:Boolean)
internal data class PerformanceDiagnostic(
    val apps:Int,val pssMiB:Double,val created:Long,val reused:Long,
    val render:PerfSamples.Summary?,val folderFirst:PerfSamples.Summary?,val folderRepeat:PerfSamples.Summary?,
    val wallpaperWork:PerfSamples.Summary?,val wallpaperFps:Double?,val search:PerfSamples.Summary?,
    val scan:PerfSamples.Summary?,val categoryLookup:PerfSamples.Summary?,val category:CategoryDiagnostic?,
    val reconcile:PerfSamples.Summary?,val reconcileNoOps:Long,val icons:CacheDiagnostic,val pinned:CacheDiagnostic,
    val catalogDelta:Long,val selectiveRemovals:Long,val firstReadyMs:Long?
)
internal object SettingsDiagnosticText{
    fun profile(context:Context,summary:ProfileScanSummary,complete:Boolean,secondaryEnabled:Boolean):String{
        if(!complete)return context.getString(R.string.profile_scan_pending)
        val personal=when(summary.personal){
            ProfileScanState.READY->R.string.profile_state_ready
            ProfileScanState.EMPTY->R.string.profile_state_empty
            ProfileScanState.QUIET,ProfileScanState.LOCKED->R.string.profile_state_paused
            ProfileScanState.UNAVAILABLE->R.string.profile_state_unavailable
        }
        return context.getString(R.string.profile_personal_status,context.getString(personal))+"\n\n"+
            if(!secondaryEnabled)context.getString(R.string.profile_secondary_off) else
                context.getString(R.string.profile_secondary_counts,summary.readyCount,summary.pausedCount,summary.unavailableCount)+
                    (if(summary.enumerationFailed)"\n"+context.getString(R.string.profile_enumeration_failed) else "")
    }
    fun sample(context:Context,label:Int,s:PerfSamples.Summary?):String=
        context.getString(label)+": "+(s?.let{context.getString(R.string.performance_sample,it.count,it.median,it.p95,it.maximum)} ?: "—")
    fun performance(context:Context,d:PerformanceDiagnostic):List<String>{
        fun line(label:Int,s:PerfSamples.Summary?)=sample(context,label,s)
        fun text(id:Int,vararg args:Any)=context.getString(id,*args)
        return listOf(
            text(R.string.performance_catalog,d.apps),text(R.string.performance_pss,d.pssMiB),
            text(R.string.performance_cells,d.created,d.reused),
            line(R.string.performance_render,d.render),line(R.string.performance_folder_first,d.folderFirst),
            line(R.string.performance_folder_repeat,d.folderRepeat),line(R.string.performance_wallpaper_work,d.wallpaperWork),
            text(R.string.performance_wallpaper_fps)+": "+(d.wallpaperFps?.let{String.format(Locale.getDefault(),"%.1f",it)} ?: "—"),
            line(R.string.performance_search,d.search),line(R.string.performance_scan,d.scan),
            line(R.string.performance_category_lookup,d.categoryLookup),
            d.category?.let{text(R.string.performance_category_queries,it.packages,it.batches,it.singles)+
                if(it.available)"" else " · "+text(R.string.performance_category_unavailable)}
                ?: text(R.string.performance_category_lookup)+": —",
            line(R.string.performance_reconcile,d.reconcile),text(R.string.performance_reconcile_noops,d.reconcileNoOps),
            text(R.string.performance_icon_cache,d.icons.size,d.icons.hits,d.icons.misses),
            text(R.string.performance_pinned_cache,d.pinned.size,d.pinned.hits,d.pinned.misses),
            text(R.string.performance_catalog_delta,d.catalogDelta,d.selectiveRemovals),
            text(R.string.performance_first_ready)+": "+(d.firstReadyMs?.let{"$it ms"} ?: "—"),
            text(R.string.performance_note)
        )
    }
    fun languageLabels(context:Context)=arrayOf(context.getString(R.string.language_system),"Русский","English")
    fun languageChoice(index:Int,current:String)=AppLanguage.choices.getOrNull(index)?.takeIf{it!=current}
}
internal class SystemSettingsDialogs(private val activity:Activity){
    fun profile(summary:ProfileScanSummary,complete:Boolean,secondaryEnabled:Boolean,rescan:()->Unit){
        AlertDialog.Builder(activity).setTitle(R.string.profile_status)
            .setMessage(SettingsDiagnosticText.profile(activity,summary,complete,secondaryEnabled))
            .setPositiveButton(android.R.string.ok,null).setNeutralButton(R.string.profile_rescan){_,_->rescan()}.show()
    }
    fun performance(snapshot:PerformanceDiagnostic,reset:()->Unit){
        AlertDialog.Builder(activity).setTitle(R.string.performance_title)
            .setMessage(SettingsDiagnosticText.performance(activity,snapshot).joinToString("\n\n"))
            .setPositiveButton(android.R.string.ok,null).setNeutralButton(R.string.performance_reset){_,_->reset()}.show()
    }
    fun language(current:String,change:(String)->Unit){
        AlertDialog.Builder(activity).setTitle(R.string.app_language)
            .setSingleChoiceItems(SettingsDiagnosticText.languageLabels(activity),AppLanguage.choices.indexOf(current)){dialog,index->
                dialog.dismiss()
                SettingsDiagnosticText.languageChoice(index,current)?.let(change)
            }.setNegativeButton(android.R.string.cancel,null).show()
    }
}
