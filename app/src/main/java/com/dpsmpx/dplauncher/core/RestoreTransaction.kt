// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** Undo journal is durable before either store changes; clearing it is the commit point. */
class RestoreTransaction<T>(
    private val pending:()->T?,
    private val prepare:(T)->Unit,
    private val apply:(T)->Unit,
    private val clear:()->Unit
){
    private fun finish(expected:T){
        check(pending()==expected){"Undo journal changed"}
        clear()
        check(pending()==null){"Undo journal not cleared"}
    }
    fun recover():Boolean{
        val old=pending() ?: return false
        apply(old)
        finish(old)
        return true
    }
    fun replace(old:T,next:T){
        check(pending()==null){"Unresolved import"}
        prepare(old)
        // Do not touch either store unless the expected undo is readable.
        check(pending()==old){"Undo journal not prepared"}
        try{
            apply(next)
            finish(old)
        }catch(e:Exception){
            try{
                // Never apply a different or corrupted journal as our rollback.
                if(pending()==old)recover()
            }catch(rollback:Exception){if(rollback!==e)e.addSuppressed(rollback)}
            throw e
        }
    }
}
