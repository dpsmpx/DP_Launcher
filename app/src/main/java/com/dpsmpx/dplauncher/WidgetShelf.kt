// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.os.Process
import android.view.View

internal class WidgetBindingState(private val prefs:SharedPreferences){
    fun active()=prefs.getInt("active",-1)
    fun pending()=prefs.getInt("pending",-1)
    fun component()=ComponentName.unflattenFromString(prefs.getString("component","").orEmpty())
    fun stage()=prefs.getInt("stage",0)
    fun height()=prefs.getInt("height",160).coerceIn(96,320)
    fun begin(id:Int,component:ComponentName):Boolean{
        if(id<=0||active()>0||pending()>0)return false
        return prefs.edit().putInt("pending",id).putString("component",component.flattenToString()).putInt("stage",0).commit()
    }
    fun stage(value:Int):Boolean=pending()>0&&value in 1..2&&prefs.edit().putInt("stage",value).commit()
    fun complete():Boolean{
        val id=pending()
        if(id<=0||active()>0)return false
        return prefs.edit().putInt("active",id).remove("pending").remove("component").remove("stage").remove("height").commit()
    }
    fun clearPending()=prefs.edit().remove("pending").remove("component").remove("stage").commit()
    fun clearActive()=prefs.edit().remove("active").remove("height").commit()
    fun resize(dp:Int)=active()>0&&dp in 96..320&&prefs.edit().putInt("height",dp).commit()
}

/** Device-local single widget host. Never rebind imported IDs or other profiles. */
internal class WidgetShelf(private val activity:Activity){
    companion object{
        const val BIND_REQUEST=821
        const val CONFIG_REQUEST=822
        private const val HOST_ID=0x445057
    }
    private val state=WidgetBindingState(activity.getSharedPreferences("widget_host",Context.MODE_PRIVATE))
    private val manager by lazy{AppWidgetManager.getInstance(activity)}
    private val host by lazy{AppWidgetHost(activity,HOST_ID)}
    private var listening=false
    fun hasActive()=state.active()>0
    fun hasPending()=state.pending()>0
    fun hasWork()=hasActive()||hasPending()
    fun pendingId()=state.pending()
    fun heightDp()=state.height()
    fun resize(dp:Int)=state.resize(dp)
    fun recover(savedPendingId:Int){
        if(hasPending()&&savedPendingId!=pendingId())cancelPending()
    }
    fun start(){if(!listening&&hasWork())runCatching{host.startListening();listening=true}}
    fun stop(){if(listening){runCatching{host.stopListening()};listening=false}}
    fun providers():List<AppWidgetProviderInfo> = runCatching{
        manager.getInstalledProvidersForProfile(Process.myUserHandle())
            .filter{it.profile==Process.myUserHandle()&&it.widgetCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN!=0}
            .sortedWith(compareBy<AppWidgetProviderInfo>{label(it).lowercase(java.util.Locale.ROOT)}.thenBy{it.provider.flattenToString()})
    }.getOrDefault(emptyList())
    fun label(info:AppWidgetProviderInfo)=runCatching{info.loadLabel(activity.packageManager)}.getOrDefault(info.provider.className)
    private fun localInfo(id:Int):AppWidgetProviderInfo?{
        if(id<=0)return null
        return runCatching{manager.getAppWidgetInfo(id)?.takeIf{it.profile==Process.myUserHandle()}}.getOrNull()
    }
    fun info()=localInfo(state.active())
    fun pendingInfo()=localInfo(pendingId())?.takeIf{it.provider==state.component()}
    private fun options()=Bundle().apply{
        putInt(AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY,AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN)
    }
    fun begin(info:AppWidgetProviderInfo){
        require(!hasWork()&&info.profile==Process.myUserHandle())
        val id=host.allocateAppWidgetId()
        if(!state.begin(id,info.provider)){
            runCatching{host.deleteAppWidgetId(id)}
            error("Widget state not durable")
        }
        // A false result must go through the Android consent activity.
        manager.bindAppWidgetIdIfAllowed(id,info.provider,options())
    }
    @Suppress("DEPRECATION")
    fun requestBind(){
        val provider=requireNotNull(state.component())
        check(state.stage(1))
        activity.startActivityForResult(Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).apply{
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,pendingId())
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER,provider)
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_OPTIONS,options())
        },BIND_REQUEST)
    }
    fun requestConfigure(){
        check(pendingInfo()!=null&&state.stage(2))
        host.startAppWidgetConfigureActivityForResult(activity,pendingId(),0,CONFIG_REQUEST,null)
    }
    fun matchesRequest(code:Int)=hasPending()&&((code==BIND_REQUEST&&state.stage()==1)||(code==CONFIG_REQUEST&&state.stage()==2))
    fun commit()=pendingInfo()!=null&&state.complete()
    fun cancelPending(){
        val id=pendingId()
        if(id>0&&runCatching{host.deleteAppWidgetId(id)}.isSuccess)state.clearPending()
    }
    fun remove():Boolean{
        val id=state.active()
        if(id<=0)return false
        if(runCatching{host.deleteAppWidgetId(id)}.isFailure)return false
        val ok=state.clearActive()
        if(!hasWork())stop()
        return ok
    }
    fun view():View?{
        val info=info() ?: return null
        return runCatching{
            val view=host.createView(activity,state.active(),info)
            view.addOnLayoutChangeListener{_,left,top,right,bottom,oldLeft,oldTop,oldRight,oldBottom->
                val w=right-left;val h=bottom-top
                if(w>0&&h>0&&(w!=oldRight-oldLeft||h!=oldBottom-oldTop)){
                    val density=activity.resources.displayMetrics.density
                    val width=(w/density).toInt();val height=(h/density).toInt()
                    @Suppress("DEPRECATION")
                    runCatching{view.updateAppWidgetSize(options(),width,height,width,height)}
                }
            }
            view
        }.getOrNull()
    }
}
