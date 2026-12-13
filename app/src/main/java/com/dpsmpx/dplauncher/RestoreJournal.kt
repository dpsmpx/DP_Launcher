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
    private val localIdentityKey="localUndoWallpaperScriptId"
    private fun pending():String?{
        if(!PrivateStorage.committed(file))return null
        val bytes=PrivateStorage.read(file,BackupDocuments.MAX_BYTES)
        return BackupDocuments.decodeUtf8(bytes)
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
            val root=org.json.JSONObject(raw)
            val hasIdentity=root.has(localIdentityKey)
            val identity=if(hasIdentity&&!root.isNull(localIdentityKey)){
                val value=root.get(localIdentityKey)
                require(value is String&&value.matches(Regex("[0-9a-f]{32}"))&&decoded.settings["dpWallpaperDsl"] is String)
                value
            }else null
            store.save(decoded.workspace)
            check(documents.applySettingsWithIdentity(prefs,decoded.settings,hasIdentity,identity)){"Settings write failed"}
        },clear={clear()}
    )
    fun recover(prefs:SharedPreferences):Boolean=synchronized(WorkspaceStore.IO_LOCK){engine(prefs).recover()}
    fun replace(old:Workspace,next:Workspace,settings:Map<String,Any>,prefs:SharedPreferences){
        synchronized(WorkspaceStore.IO_LOCK){
            check(!hasPending()){"Unresolved import"}
            val snapshot=prefs.all
            val portableBefore=documents.encodeSettings(old,snapshot.filterValues{it!=null}.mapValues{it.value!!})
            // Validate both portable snapshots before changing either persistent store.
            val decodedBefore=documents.decode(portableBefore)
            val after=documents.encodeSettings(next,settings)
            check(documents.decode(after).settings==settings){"Unsupported import settings"}
            val active=(snapshot[WallpaperLibrary.ACTIVE_SCRIPT] as? String)?.takeIf{
                it.matches(Regex("[0-9a-f]{32}"))&&decodedBefore.settings["dpWallpaperDsl"] is String
            }
            val before=org.json.JSONObject(portableBefore).put(localIdentityKey,active ?: org.json.JSONObject.NULL).toString()
            require(before.toByteArray(Charsets.UTF_8).size<=BackupDocuments.MAX_BYTES)
            // User-visible recovery export remains portable; the local ID stays private.
            documents.recovery(portableBefore)
            engine(prefs).replace(before,after)
        }
    }
}
