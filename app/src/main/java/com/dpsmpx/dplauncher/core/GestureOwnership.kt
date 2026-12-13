// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** At most one stream can navigate. Overlap invalidates every stream until all end. */
internal class GestureOwnership<T:Any>{
    private val streams=linkedSetOf<T>()
    private var blocked=false
    val busy get()=streams.isNotEmpty()
    fun begin(stream:T):Boolean{
        if(streams.isNotEmpty())blocked=true
        streams.add(stream)
        return owns(stream)
    }
    fun owns(stream:T)=!blocked&&streams.size==1&&stream in streams
    fun invalidate(stream:T){if(stream in streams)blocked=true}
    fun invalidateAll(){if(streams.isNotEmpty())blocked=true}
    fun end(stream:T){
        streams.remove(stream)
        if(streams.isEmpty())blocked=false
    }
    fun reset(){streams.clear();blocked=false}
}
