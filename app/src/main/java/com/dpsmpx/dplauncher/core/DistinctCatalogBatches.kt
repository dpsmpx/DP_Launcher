// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** Keep only the deduplication set and one bounded batch, not a second
 * full distinct list. Consumers must finish synchronously before returning. */
internal object DistinctCatalogBatches{
    fun visit(names:Iterable<String>,checkpoint:()->Unit={},consume:(List<String>)->Unit):Int{
        checkpoint()
        val seen=HashSet<String>()
        val batch=ArrayList<String>(128)
        var sinceCheck=0
        fun flush(){
            if(batch.isEmpty())return
            checkpoint()
            consume(batch)
            checkpoint()
            batch.clear()
        }
        for(name in names){
            if(++sinceCheck==128){checkpoint();sinceCheck=0}
            if(seen.add(name)){
                batch.add(name)
                if(batch.size==128)flush()
            }
        }
        flush()
        checkpoint()
        return seen.size
    }
}
