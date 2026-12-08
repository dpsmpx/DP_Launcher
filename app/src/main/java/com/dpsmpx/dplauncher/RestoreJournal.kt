// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.content.SharedPreferences
import android.util.AtomicFile
import com.dpsmpx.dplauncher.core.RestoreTransaction
import com.dpsmpx.dplauncher.core.Workspace
import java.io.File

/** Private undo log; no user-controlled path and no silent overwrite of corrupt journal. */
class RestoreJournal(context:Context,private val store:WorkspaceStore,private val documents:BackupDocuments){
    private val file=AtomicFile(File(context.filesDir,"restore-pending.json"))
    private fun pending():String?{
        if(!PrivateStorage.committed(file))return null
        val bytes=PrivateStorage.read(file,BackupDocuments.MAX_BYTES)
        return String(bytes,Charsets.UTF_8)
    }
    fun hasPending()=PrivateStorage.committed(file)
    private fun prepare(raw:String){
        PrivateStorage.write(file,raw.toByteArray(Charsets.UTF_8),BackupDocuments.MAX_BYTES)
        check(pending()==raw)
    }
    private fun clear(){file.delete();check(!hasPending())}
    private fun engine(prefs:SharedPreferences)=RestoreTransaction(
        pending={pending()},prepare={raw:String->prepare(raw)},
        apply={raw->
            val decoded=documents.decode(raw)
            store.save(decoded.workspace)
            check(documents.applySettings(prefs,decoded.settings)){"Settings write failed"}
        },clear={clear()}
    )
    fun recover(prefs:SharedPreferences):Boolean=synchronized(WorkspaceStore.IO_LOCK){engine(prefs).recover()}
    fun replace(old:Workspace,next:Workspace,settings:Map<String,Any>,prefs:SharedPreferences){
        synchronized(WorkspaceStore.IO_LOCK){
            check(!hasPending()){"Unresolved import"}
            val before=documents.encode(old,prefs)
            // Validate both snapshots before changing either persistent store.
            documents.decode(before)
            val after=documents.encodeSettings(next,settings)
            documents.decode(after)
            documents.recovery(before)
            engine(prefs).replace(before,after)
        }
    }
}
