// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** Main-thread catalog events captured by a scan. Merging a discarded scan's
 * batch back into pending changes prevents a later event losing earlier work.
 * A large burst or unknown identity falls back to conservative full reset. */
internal data class CatalogIconChanges private constructor(val full:Boolean,val ids:Set<String>){
    fun merge(other:CatalogIconChanges):CatalogIconChanges{
        if(full||other.full)return FULL
        if(ids.isEmpty())return other
        if(other.ids.isEmpty())return this
        return forIds(ids.asSequence().plus(other.ids.asSequence()).asIterable())
    }
    fun affectsPersonal()=full||ids.any{it.startsWith(ProfileIdentity.PERSONAL)}
    /** Equal search rows can still need a new drawable. Pinned icons use a
     * separate cache evicted for personal events; web/folder icons are not app results. */
    fun affectsRow(kind:Kind,id:String):Boolean=when(kind){
        Kind.APP->full||id in ids
        Kind.PINNED->affectsPersonal()
        else->false
    }
    fun requiresPackReload(selected:String,individual:Iterable<String>):Boolean{
        if(full)return true
        if(selected.isNotBlank()&&ProfileIdentity.PERSONAL+selected in ids)return true
        return individual.any{ProfileIdentity.PERSONAL+it in ids}
    }
    companion object{
        const val MAX_IDS=256
        val NONE=CatalogIconChanges(false,emptySet())
        val FULL=CatalogIconChanges(true,emptySet())
        fun forIds(ids:Iterable<String>):CatalogIconChanges{
            val result=linkedSetOf<String>()
            for(id in ids){
                result.add(id)
                if(result.size>MAX_IDS)return FULL
            }
            return if(result.isEmpty())NONE else CatalogIconChanges(false,java.util.Collections.unmodifiableSet(result))
        }
    }
}
