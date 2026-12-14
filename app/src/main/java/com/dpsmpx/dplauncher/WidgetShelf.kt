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
import com.dpsmpx.dplauncher.core.WidgetRecord
import com.dpsmpx.dplauncher.core.WidgetBindingHealth
import com.dpsmpx.dplauncher.core.WidgetSizeDp
import com.dpsmpx.dplauncher.core.WidgetSizeDelivery
import com.dpsmpx.dplauncher.core.WidgetProviderIdentity
import com.dpsmpx.dplauncher.core.WidgetViewEpoch
import com.dpsmpx.dplauncher.core.WidgetRequestCodes
import com.dpsmpx.dplauncher.core.WidgetBindingFlow
import com.dpsmpx.dplauncher.core.WidgetPresentation
import com.dpsmpx.dplauncher.core.WidgetProviderRevision
import com.dpsmpx.dplauncher.core.WidgetRecoveryPolicy
import android.os.Build
import android.util.SizeF
import org.json.JSONArray
import org.json.JSONObject

internal class WidgetBindingState(private val prefs:SharedPreferences){
    private data class Decoded(val records:List<WidgetRecord>?)
    private val decoded=com.dpsmpx.dplauncher.core.RawPreferenceSnapshot<Decoded>()
    private fun read():List<WidgetRecord>?=runCatching{
        val raw=prefs.getString("records",null)
        if(raw==null){
            val old=prefs.getInt("active",-1)
            if(old>0)listOf(WidgetRecord(old,prefs.getInt("height",160).coerceIn(96,320),false))else emptyList()
        }else decoded.get(raw){value->Decoded(runCatching{
            val array=JSONArray(value)
            require(array.length()<=WidgetRecord.MAX_COUNT)
            (0 until array.length()).map{index->
                val obj=array.getJSONObject(index)
                fun slot(key:String):Int?=if(!obj.has(key)||obj.isNull(key))null else{
                    val value=obj.get(key);require(value is Int);value
                }
                fun flag(key:String):Boolean?=if(!obj.has(key)||obj.isNull(key))null else{
                    val value=obj.get(key);require(value is Boolean);value
                }
                val id=obj.get("id");val height=obj.get("height");val half=obj.get("half")
                require(id is Int&&height is Int&&half is Boolean)
                WidgetRecord(id,height,half,
                    slot("portraitSlot"),slot("landscapeSlot"),
                    slot("portraitSpan"),slot("landscapeSpan"),
                    slot("portraitHeight"),slot("landscapeHeight"),
                    flag("portraitHalf"),flag("landscapeHalf")).also{require(it.valid())}
            }.also{records->require(records.map{it.id}.distinct().size==records.size)}
                .let{java.util.Collections.unmodifiableList(it)}
        }.getOrNull())}.records
    }.getOrNull()
    fun records()=read().orEmpty()
    fun recordsReadable()=read()!=null
    private val pendingKeys=setOf("pending","component","stage","pendingHalf","pendingRequestSequence","pendingReplacement")
    private data class Pending(val id:Int,val component:ComponentName,val stage:Int,val half:Boolean,val sequence:Int?,val replacement:Int?)
    private fun pendingState():Pending?{
        val snapshot=prefs.all
        val id=snapshot["pending"] as? Int ?: return null
        val component=(snapshot["component"] as? String)?.let(ComponentName::unflattenFromString) ?: return null
        val stage=snapshot["stage"] as? Int ?: return null
        val half=snapshot["pendingHalf"] as? Boolean
        if(id<=0||component.packageName.isBlank()||component.className.isBlank()||stage !in 0..2||
            (snapshot.containsKey("pendingHalf")&&half==null))return null
        val sequence=snapshot["pendingRequestSequence"] as? Int
        val counter=snapshot["widgetRequestCounter"] as? Int
        // New requests persist both fields together. Missing or altered fields are not legacy.
        if(snapshot.containsKey("pendingRequestSequence")||snapshot.containsKey("widgetRequestCounter")){
            if(sequence==null||counter!=sequence||sequence !in 0 until WidgetRequestCodes.CAPACITY)return null
        }
        val replacement=if(snapshot.containsKey("pendingReplacement")){
            val old=snapshot["pendingReplacement"] as? Int ?: return null
            if(old<=0||old==id||sequence==null)return null
            old
        }else null
        return Pending(id,component,stage,half ?: false,sequence,replacement)
    }
    fun hasPendingMetadata()=prefs.all.keys.any{it in pendingKeys}
    fun pendingSnapshot():Map<String,Any?> = prefs.all.filterKeys{it in pendingKeys||it=="widgetRequestCounter"}
    fun pending()=pendingState()?.id ?: -1
    fun component()=pendingState()?.component
    fun stage()=pendingState()?.stage ?: -1
    fun pendingSequence()=pendingState()?.sequence
    fun pendingReplacement()=pendingState()?.replacement
    fun requestCode(stage:Int):Int?{
        val pending=pendingState() ?: return null
        if(pending.stage!=stage||cancellablePendingId()==null)return null
        return WidgetRequestCodes.code(pending.sequence,stage)
    }
    fun matchesRequest(code:Int)=requestCode(1)==code||requestCode(2)==code
    fun pendingRecord():WidgetRecord{
        val pending=pendingState() ?: return WidgetRecord(-1)
        if(pending.replacement==null)return WidgetRecord(pending.id,160,pending.half)
        val old=read()?.singleOrNull{it.id==pending.replacement} ?: return WidgetRecord(-1)
        if(providerIdentity(old.id)!=pending.component.flattenToString())return WidgetRecord(-1)
        return old.copy(id=pending.id)
    }
    /** A damaged pending record must never authorize deletion of an active binding. */
    fun cancellablePendingId():Int?{
        val records=read() ?: return null
        val pending=pendingState() ?: return null
        return pending.id.takeIf{id->records.none{it.id==id}}
    }
    private fun encode(records:List<WidgetRecord>)=JSONArray().apply{
        records.forEach{record->put(JSONObject().put("id",record.id).put("height",record.heightDp).put("half",record.half).apply{
            record.portraitSlot?.let{put("portraitSlot",it)}
            record.landscapeSlot?.let{put("landscapeSlot",it)}
            record.portraitSpan?.let{put("portraitSpan",it)}
            record.landscapeSpan?.let{put("landscapeSpan",it)}
            record.portraitHeight?.let{put("portraitHeight",it)}
            record.landscapeHeight?.let{put("landscapeHeight",it)}
            record.portraitHalf?.let{put("portraitHalf",it)}
            record.landscapeHalf?.let{put("landscapeHalf",it)}
        })}
    }.toString()
    private fun providerKey(id:Int)="provider_identity_$id"
    /** Legacy records have no pin. A damaged pin is never treated as legacy. */
    fun providerIdentity(id:Int):String?{
        val key=providerKey(id)
        val snapshot=prefs.all
        if(!snapshot.containsKey(key))return null
        val raw=snapshot[key] as? String ?: return ""
        val component=ComponentName.unflattenFromString(raw) ?: return ""
        return if(component.packageName.isNotBlank()&&component.className.isNotBlank()&&
            raw==component.flattenToString())raw else ""
    }
    private fun save(records:List<WidgetRecord>,clearPending:Boolean=false,
                     pin:Pair<Int,String>?=null,removedId:Int?=null):Boolean{
        if(records.size>WidgetRecord.MAX_COUNT||records.any{!it.valid()}||records.map{it.id}.distinct().size!=records.size)return false
        val editor=prefs.edit().putString("records",encode(records)).remove("active").remove("height")
        if(clearPending)pendingKeys.forEach{editor.remove(it)}
        pin?.let{editor.putString(providerKey(it.first),it.second)}
        removedId?.let{editor.remove(providerKey(it))}
        return editor.commit()
    }
    fun begin(id:Int,component:ComponentName,half:Boolean=false,replacement:Int?=null):Boolean{
        val records=read() ?: return false
        if(id<=0||component.packageName.isBlank()||component.className.isBlank()||
            records.any{it.id==id}||hasPendingMetadata())return false
        if(replacement==null){
            if(records.size>=WidgetRecord.MAX_COUNT)return false
        }else if(records.none{it.id==replacement}||providerIdentity(replacement)!=component.flattenToString())return false
        val snapshot=prefs.all
        val previous=if(snapshot.containsKey("widgetRequestCounter"))
            snapshot["widgetRequestCounter"] as? Int ?: return false else -1
        val sequence=WidgetRequestCodes.next(previous) ?: return false
        return prefs.edit().putInt("pending",id).putString("component",component.flattenToString())
            .putInt("stage",0).putBoolean("pendingHalf",half).putInt("pendingRequestSequence",sequence)
            .putInt("widgetRequestCounter",sequence).apply{
                replacement?.let{putInt("pendingReplacement",it)}
            }.commit()
    }
    fun stage(value:Int):Boolean{
        val current=pendingState() ?: return false
        if(cancellablePendingId()==null||value !in 1..2||value<current.stage)return false
        if(value==current.stage)return true
        return prefs.edit().putInt("stage",value).commit()
    }
    fun complete():Boolean{
        val records=read() ?: return false
        val pending=pendingState() ?: return false
        val record=pendingRecord()
        if(!record.valid()||records.any{it.id==record.id})return false
        val old=pending.replacement
        val next=if(old==null)records+record else WidgetRecoveryPolicy.replacement(records,old,record.id) ?: return false
        return save(next,true,pin=record.id to pending.component.flattenToString(),removedId=old)
    }
    fun clearPending()=prefs.edit().apply{pendingKeys.forEach{remove(it)}}.commit()
    /** Explicit repair only: never erase active records or authorize a host deletion. */
    fun discardUnverifiedPending():Boolean{
        if(!recordsReadable()||!hasPendingMetadata()||cancellablePendingId()!=null)return false
        return clearPending()
    }
    fun clearActive(id:Int):Boolean{
        val records=read() ?: return false
        if(records.none{it.id==id})return false
        return save(records.filterNot{it.id==id},removedId=id)
    }
    fun update(record:WidgetRecord):Boolean{
        val records=read() ?: return false
        if(!record.valid()||records.none{it.id==record.id})return false
        return save(records.map{if(it.id==record.id)record else it})
    }
    fun move(id:Int,delta:Int):Boolean{
        val records=read()?.toMutableList() ?: return false
        if(delta !in listOf(-1,1))return false
        val from=records.indexOfFirst{it.id==id}
        val to=from+delta
        if(from<0||to !in records.indices)return false
        java.util.Collections.swap(records,from,to)
        return save(records)
    }
}

/** Device-local bounded widget shelf. Never rebind imported IDs or other profiles. */
internal class WidgetShelf(private val activity:Activity,private val onProvidersChanged:()->Unit={}){
    companion object{
        fun isWidgetRequest(code:Int)=WidgetRequestCodes.reserved(code)
        private const val HOST_ID=0x445057
    }
    private val state=WidgetBindingState(activity.getSharedPreferences("widget_host",Context.MODE_PRIVATE))
    private val manager by lazy{AppWidgetManager.getInstance(activity)}
    private val host by lazy{object:AppWidgetHost(activity,HOST_ID){
        override fun onProvidersChanged(){
            super.onProvidersChanged()
            this@WidgetShelf.onProvidersChanged.invoke()
        }
        override fun onProviderChanged(appWidgetId:Int,appWidget:AppWidgetProviderInfo){
            super.onProviderChanged(appWidgetId,appWidget)
            this@WidgetShelf.onProvidersChanged.invoke()
        }
    }}
    private var listening=false
    private var restoredRequestAllowed=true
    private val viewEpoch=WidgetViewEpoch()
    fun records()=state.records()
    fun recordsReadable()=state.recordsReadable()
    fun hasPending()=state.hasPendingMetadata()
    fun pendingSnapshot()=state.pendingSnapshot()
    fun pendingNeedsRepair()=hasPending()&&recordsReadable()&&state.cancellablePendingId()==null
    fun discardUnverifiedPending()=state.discardUnverifiedPending()
    fun hasWork()=records().isNotEmpty()||hasPending()
    fun pendingId()=state.pending()
    fun pendingSequence()=state.pendingSequence()
    fun restorablePendingId()=if(restoredRequestAllowed)pendingId() else -1
    fun restorablePendingSequence()=if(restoredRequestAllowed)pendingSequence() else null
    fun pendingRecord()=state.pendingRecord()
    fun pendingReplacement()=state.pendingReplacement()
    fun update(record:WidgetRecord)=state.update(record)
    fun move(id:Int,delta:Int)=state.move(id,delta)
    fun recover(savedPendingId:Int,savedSequence:Int?,restored:Boolean){
        if(!hasPending())return
        if(!restored){
            // A fresh Activity has no outstanding external result to resume.
            restoredRequestAllowed=false
            cancelPending()
            return
        }
        // A stale saved instance must never delete or receive a newer transaction.
        // Leave the durable pending record for explicit cancellation/repair instead.
        restoredRequestAllowed=WidgetBindingFlow.sameRestoredRequest(savedPendingId,savedSequence,pendingId(),pendingSequence())
    }
    fun start(){if(!listening&&hasWork())runCatching{host.startListening();listening=true}}
    fun isListening()=listening
    fun stop(){if(listening){runCatching{host.stopListening()};listening=false}}
    fun providers():List<AppWidgetProviderInfo> = runCatching{
        manager.getInstalledProvidersForProfile(Process.myUserHandle())
            .filter{identity(it).isNotBlank()}
            .distinctBy{it.provider}
            .map{it to label(it).lowercase(java.util.Locale.ROOT)}
            .sortedWith(compareBy({it.second},{it.first.provider.flattenToString()}))
            .map{it.first}
    }.getOrDefault(emptyList())
    fun currentProvider(component:ComponentName):AppWidgetProviderInfo?=runCatching{
        manager.getInstalledProvidersForProfile(Process.myUserHandle())
            .filter{it.provider==component&&identity(it).isNotBlank()}.singleOrNull()
    }.getOrNull()
    fun label(info:AppWidgetProviderInfo)=runCatching{info.loadLabel(activity.packageManager)}.getOrDefault(info.provider.className)
    private fun identity(info:AppWidgetProviderInfo):String=
        if(info.profile==Process.myUserHandle()&&info.widgetCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN!=0&&
            info.provider.packageName.isNotBlank()&&info.provider.className.isNotBlank())
            info.provider.flattenToString() else ""
    private fun localInfo(id:Int):AppWidgetProviderInfo?{
        if(id<=0)return null
        return runCatching{manager.getAppWidgetInfo(id)?.takeIf{identity(it).isNotBlank()}}.getOrNull()
    }
    private fun matchesIdentity(id:Int,info:AppWidgetProviderInfo)=
        WidgetProviderIdentity.matches(state.providerIdentity(id),identity(info))
    private fun revision(info:AppWidgetProviderInfo)=WidgetProviderRevision(
        identity(info),info.configure?.flattenToString(),info.minWidth,info.minHeight,
        info.minResizeWidth,info.minResizeHeight,info.resizeMode,
        if(Build.VERSION.SDK_INT>=31)info.targetCellWidth else 0,
        if(Build.VERSION.SDK_INT>=31)info.targetCellHeight else 0,
        if(Build.VERSION.SDK_INT>=31)info.maxResizeWidth else 0,
        if(Build.VERSION.SDK_INT>=31)info.maxResizeHeight else 0,
        info.initialLayout,info.widgetCategory)
    data class Binding(val record:WidgetRecord,val health:WidgetBindingHealth,val info:AppWidgetProviderInfo?)
    fun presentation(bindings:List<Binding> = bindings()):Map<Int,WidgetPresentation> =
        bindings.associate{it.record.id to WidgetPresentation(it.health,it.info?.let(::revision))}
    fun bindings():List<Binding>{
        val records=records()
        if(records.isEmpty())return emptyList()
        val owned=ownedIds()
        return records.map{record->
            val info=if(owned!=null&&record.id in owned)localInfo(record.id) else null
            val matches=info!=null&&matchesIdentity(record.id,info)
            Binding(record,WidgetBindingHealth.resolve(record.id,owned,info!=null,matches),info?.takeIf{matches})
        }
    }
    fun info(id:Int):AppWidgetProviderInfo?{
        if(records().none{it.id==id}||id !in (ownedIds() ?: return null))return null
        return localInfo(id)?.takeIf{matchesIdentity(id,it)}
    }
    fun pendingInfo():AppWidgetProviderInfo?{
        val id=state.cancellablePendingId() ?: return null
        if(id !in (ownedIds() ?: return null))return null
        return localInfo(id)?.takeIf{it.provider==state.component()}
    }
    private fun options()=Bundle().apply{
        putInt(AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY,AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN)
    }
    fun recoveryProvider(id:Int):AppWidgetProviderInfo?{
        if(records().none{it.id==id})return null
        val expected=state.providerIdentity(id) ?: return null
        val component=ComponentName.unflattenFromString(expected) ?: return null
        val current=currentProvider(component) ?: return null
        return current.takeIf{WidgetRecoveryPolicy.eligible(id,ownedIds(),expected,identity(it))}
    }
    fun savedProviderName(id:Int):String?=state.providerIdentity(id)?.takeIf{it.isNotBlank()}
    fun begin(info:AppWidgetProviderInfo,half:Boolean=false,replacement:Int?=null){
        require(recordsReadable()&&!hasPending()&&identity(info).isNotBlank())
        val current=requireNotNull(currentProvider(info.provider)){"Widget provider unavailable"}
        if(replacement==null)require(records().size<WidgetRecord.MAX_COUNT)
        else require(recoveryProvider(replacement)?.provider==current.provider)
        val id=host.allocateAppWidgetId()
        if(!state.begin(id,current.provider,half,replacement)){
            runCatching{host.deleteAppWidgetId(id)}
            error("Widget state not durable")
        }
        restoredRequestAllowed=true
        // A false result must go through the Android consent activity.
        manager.bindAppWidgetIdIfAllowed(id,current.provider,options())
    }
    @Suppress("DEPRECATION")
    fun requestBind(){
        val provider=requireNotNull(state.component())
        val id=requireNotNull(state.cancellablePendingId())
        check(restoredRequestAllowed&&currentProvider(provider)!=null&&id in (ownedIds() ?: emptySet()))
        // Null from a successful platform query is unbound. Foreign providers
        // and query failures must not open another consent transaction.
        val unbound=runCatching{manager.getAppWidgetInfo(id)==null}.getOrDefault(false)
        check(WidgetBindingFlow.mayRequestBind(state.stage(),unbound))
        check(state.stage(1))
        val requestCode=requireNotNull(state.requestCode(1))
        activity.startActivityForResult(Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).apply{
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id)
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER,provider)
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_OPTIONS,options())
        },requestCode)
    }
    fun requestConfigure(){
        val info=requireNotNull(pendingInfo())
        val live=requireNotNull(currentProvider(info.provider))
        check(restoredRequestAllowed&&WidgetBindingFlow.mayRequestConfigure(state.stage(),
            info.configure!=null,info.configure==live.configure))
        val id=requireNotNull(state.cancellablePendingId())
        check(state.stage(2))
        val requestCode=requireNotNull(state.requestCode(2))
        host.startAppWidgetConfigureActivityForResult(activity,id,0,requestCode,null)
    }
    fun matchesRequest(code:Int)=restoredRequestAllowed&&state.matchesRequest(code)
    fun isBindRequest(code:Int)=restoredRequestAllowed&&state.requestCode(1)==code
    fun commit():Boolean{
        if(!restoredRequestAllowed)return false
        val info=pendingInfo() ?: return false
        val live=currentProvider(info.provider) ?: return false
        val old=state.pendingReplacement()
        if(old!=null&&!WidgetRecoveryPolicy.eligible(old,ownedIds(),state.providerIdentity(old),identity(live)))return false
        val ok=WidgetBindingFlow.mayComplete(state.stage(),info.configure!=null,info.configure==live.configure)&&state.complete()
        if(ok&&old!=null)viewEpoch.forget(old)
        return ok
    }
    private fun ownedIds():Set<Int>?=runCatching{host.appWidgetIds.toSet()}.getOrNull()
    /** Delete only an owned ID whose current provider agrees with the durable pin.
     * A failed system query is not equivalent to an unbound ID.
     * A mismatch permits explicit local cleanup, never system deletion.
     */
    private fun deleteIfVerified(id:Int,owned:Set<Int>,expected:String?):Boolean{
        if(id !in owned)return true
        val current=runCatching{manager.getAppWidgetInfo(id)?.let(::identity)}
        if(current.isFailure)return false
        if(!WidgetProviderIdentity.mayDelete(expected,current.getOrNull()))return true
        return runCatching{host.deleteAppWidgetId(id)}.isSuccess
    }
    fun cancelPending():Boolean{
        val id=state.cancellablePendingId() ?: return false
        val owned=ownedIds() ?: return false
        // An already removed ID requires no system deletion. Never delete
        // an ID belonging to a different host.
        val expected=state.component()?.flattenToString() ?: return false
        if(!deleteIfVerified(id,owned,expected))return false
        val ok=state.clearPending()
        if(ok&&!hasWork())stop()
        return ok
    }
    fun remove(id:Int):Boolean{
        if(records().none{it.id==id})return false
        val owned=ownedIds() ?: return false
        if(!deleteIfVerified(id,owned,state.providerIdentity(id)))return false
        val ok=state.clearActive(id)
        if(ok)viewEpoch.forget(id)
        if(!hasWork())stop()
        return ok
    }
    fun view(id:Int):View?{
        val info=info(id) ?: return null
        return runCatching{
            val view=host.createView(activity,id,info)
            val token=viewEpoch.activate(id)
            val initialRevision=revision(info)
            val delivery=WidgetSizeDelivery()
            fun publishSize(w:Int,h:Int){
                if(!view.isAttachedToWindow||!viewEpoch.isCurrent(id,token))return
                val size=WidgetSizeDp.fromPixels(w,h,view.resources.displayMetrics.density) ?: return
                if(!delivery.needs(size))return
                // A provider can disappear or change between creation and layout.
                val live=this@WidgetShelf.info(id)
                if(live==null||revision(live)!=initialRevision)return
                val modern=Build.VERSION.SDK_INT>=31&&runCatching{
                    view.updateAppWidgetSize(options(),listOf(SizeF(size.width.toFloat(),size.height.toFloat())))
                }.isSuccess
                @Suppress("DEPRECATION")
                val accepted=modern||runCatching{
                    view.updateAppWidgetSize(options(),size.width,size.height,size.width,size.height)
                }.isSuccess
                if(accepted)delivery.delivered(size)
            }
            view.addOnLayoutChangeListener{_,left,top,right,bottom,_,_,_,_->publishSize(right-left,bottom-top)}
            view.addOnAttachStateChangeListener(object:View.OnAttachStateChangeListener{
                override fun onViewAttachedToWindow(v:View){publishSize(v.width,v.height)}
                override fun onViewDetachedFromWindow(v:View){}
            })
            view
        }.getOrNull()
    }
}
