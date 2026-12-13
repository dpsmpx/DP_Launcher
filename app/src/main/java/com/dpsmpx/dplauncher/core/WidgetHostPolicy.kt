// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

internal enum class WidgetBindingHealth{
    READY, HOST_UNAVAILABLE, NOT_OWNED, PROVIDER_UNAVAILABLE, PROVIDER_CHANGED;
    companion object{
        fun resolve(id:Int,owned:Set<Int>?,providerAvailable:Boolean,providerMatches:Boolean=true)=when{
            owned==null->HOST_UNAVAILABLE
            id<=0||id !in owned->NOT_OWNED
            !providerAvailable->PROVIDER_UNAVAILABLE
            !providerMatches->PROVIDER_CHANGED
            else->READY
        }
    }
}
internal data class WidgetSizeDp(val width:Int,val height:Int){
    companion object{
        fun fromPixels(width:Int,height:Int,density:Float):WidgetSizeDp?{
            if(width<=0||height<=0||!density.isFinite()||density<=0f)return null
            val w=width/density;val h=height/density
            if(!w.isFinite()||!h.isFinite()||w>Int.MAX_VALUE.toFloat()||h>Int.MAX_VALUE.toFloat())return null
            return WidgetSizeDp(w.toInt().coerceAtLeast(1),h.toInt().coerceAtLeast(1))
        }
    }
}
/** Per host view, not persisted. A failed delivery can be retried on later layout. */
internal class WidgetSizeDelivery{
    private var sent:WidgetSizeDp?=null
    fun needs(size:WidgetSizeDp)=sent!=size
    fun delivered(size:WidgetSizeDp){sent=size}
}

/** Null expected identity denotes a legacy binding; an empty identity is damaged metadata.
 * Null actual identity denotes a successful query for an unbound ID, not a query failure.
 */
internal object WidgetProviderIdentity{
    fun matches(expected:String?,actual:String)=actual.isNotBlank()&&
        (expected==null||expected.isNotBlank()&&expected==actual)
    fun mayDelete(expected:String?,actual:String?)=
        if(actual==null)expected==null||expected.isNotBlank() else matches(expected,actual)
}
/** Only the last successfully created view for an ID may deliver dimensions. */
internal class WidgetViewEpoch{
    private val current=mutableMapOf<Int,Any>()
    fun activate(id:Int):Any=Any().also{current[id]=it}
    fun isCurrent(id:Int,token:Any)=current[id]===token
    fun forget(id:Int){current.remove(id)}
}

/** Reserve a disjoint, non-reused activity-result pair for each durable binding.
 * Exhaustion fails closed instead of letting a late callback address a later binding.
 * Null sequence denotes a pre-dev.78 pending record only.
 */
internal object WidgetRequestCodes{
    const val LEGACY_BIND=821
    const val LEGACY_CONFIG=822
    const val FIRST=0x4000
    const val CAPACITY=8192
    private const val LAST=FIRST+CAPACITY*2-1
    fun reserved(code:Int)=code==LEGACY_BIND||code==LEGACY_CONFIG||code in FIRST..LAST
    fun next(previous:Int):Int?=if(previous in -1 until CAPACITY-1)previous+1 else null
    fun code(sequence:Int?,stage:Int):Int?{
        if(stage !in 1..2)return null
        if(sequence==null)return if(stage==1)LEGACY_BIND else LEGACY_CONFIG
        if(sequence !in 0 until CAPACITY)return null
        return FIRST+sequence*2+stage-1
    }
}

/** Durable transaction identity and legal external stages; stage 0 has no outstanding consent. */
internal object WidgetBindingFlow{
    fun sameRestoredRequest(savedId:Int,savedSequence:Int?,pendingId:Int,pendingSequence:Int?):Boolean=
        pendingId>0&&savedId==pendingId&&savedSequence==pendingSequence&&
            (pendingSequence==null||pendingSequence in 0 until WidgetRequestCodes.CAPACITY)
    fun mayRequestBind(stage:Int,unbound:Boolean)=stage==0&&unbound
    fun mayRequestConfigure(stage:Int,hasConfiguration:Boolean,configurationMatches:Boolean)=
        stage in 0..1&&hasConfiguration&&configurationMatches
    fun mayComplete(stage:Int,hasConfiguration:Boolean,configurationMatches:Boolean)=
        configurationMatches&&if(hasConfiguration)stage==2 else stage in 0..1
}

/** Value snapshot of layout-affecting provider metadata, not a RemoteViews cache. */
internal data class WidgetProviderRevision(
    val component:String,val configuration:String?,val minimumWidth:Int,val minimumHeight:Int,
    val resizeWidth:Int,val resizeHeight:Int,val resizeMode:Int,val targetWidth:Int,val targetHeight:Int,
    val maximumWidth:Int,val maximumHeight:Int,val initialLayout:Int,val category:Int
)
internal data class WidgetPresentation(val health:WidgetBindingHealth,val revision:WidgetProviderRevision?)

/** Recovery is a new consent transaction, not reuse or deletion of the lost system ID. */
internal object WidgetRecoveryPolicy{
    fun eligible(id:Int,owned:Set<Int>?,expected:String?,actual:String?)=
        id>0&&owned!=null&&id !in owned&&!expected.isNullOrBlank()&&expected==actual
    fun replacement(records:List<WidgetRecord>,oldId:Int,newId:Int):List<WidgetRecord>?{
        if(newId<=0||oldId<=0||records.any{it.id==newId}||records.count{it.id==oldId}!=1)return null
        return records.map{if(it.id==oldId)it.copy(id=newId)else it}
    }
}
