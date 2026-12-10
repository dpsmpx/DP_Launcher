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
