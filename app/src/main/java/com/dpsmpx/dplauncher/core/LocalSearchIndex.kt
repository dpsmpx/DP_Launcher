// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** Main-thread owner of the prepared local search index. The caller supplies
 * immutable workspace projections and the persisted alias/configuration keys.
 * No contact or network data is retained here. */
internal class LocalSearchIndex {
    private class Snapshot(
        var entries:List<Entry>,
        val rawAliases:String,
        val extended:Boolean,
        val prepared:SearchMatcher.Prepared
    )
    private var snapshot:Snapshot?=null
    val entryCount:Int get()=snapshot?.entries?.size ?: 0

    fun search(
        entries:List<Entry>,rawAliases:String,extended:Boolean,
        query:String,mode:SearchMode,decodeAliases:(String)->Map<String,List<String>>
    ):List<Entry>{
        val current=snapshot
        val active=if(current!=null&&current.rawAliases==rawAliases&&current.extended==extended&&
            (current.entries===entries||current.entries==entries)){
            // Workspace may publish an equal list after releasing projections.
            // Retain the newest list identity so subsequent queries remain O(1).
            current.also{it.entries=entries}
        }else{
            // Publish all keys together only after preparation succeeds.
            Snapshot(entries,rawAliases,extended,SearchMatcher.prepare(entries,decodeAliases(rawAliases),extended))
                .also{snapshot=it}
        }
        return active.prepared.searchMode(query,mode)
    }

    fun clear(){snapshot=null}
}
