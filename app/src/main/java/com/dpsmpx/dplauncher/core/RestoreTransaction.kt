// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** Undo journal is durable before either store changes; clearing it is the commit point. */
class RestoreTransaction<T>(
    private val pending:()->T?,
    private val prepare:(T)->Unit,
    private val apply:(T)->Unit,
    private val clear:()->Unit
){
    fun recover():Boolean{
        val old=pending() ?: return false
        apply(old)
        clear()
        return true
    }
    fun replace(old:T,next:T){
        check(pending()==null){"Unresolved import"}
        prepare(old)
        try{
            apply(next)
            clear()
        }catch(e:Exception){
            try{recover()}catch(rollback:Exception){e.addSuppressed(rollback)}
            throw e
        }
    }
}
