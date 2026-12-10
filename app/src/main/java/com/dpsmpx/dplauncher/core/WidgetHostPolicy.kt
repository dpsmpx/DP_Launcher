// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

internal enum class WidgetBindingHealth{
    READY, HOST_UNAVAILABLE, NOT_OWNED, PROVIDER_UNAVAILABLE;
    companion object{
        fun resolve(id:Int,owned:Set<Int>?,providerAvailable:Boolean)=when{
            owned==null->HOST_UNAVAILABLE
            id<=0||id !in owned->NOT_OWNED
            !providerAvailable->PROVIDER_UNAVAILABLE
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
