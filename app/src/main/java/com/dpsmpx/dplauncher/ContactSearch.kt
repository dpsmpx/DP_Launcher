// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.CancellationSignal
import android.provider.ContactsContract.CommonDataKinds.Phone
import com.dpsmpx.dplauncher.core.PhoneHit
import com.dpsmpx.dplauncher.core.SearchSources

/** Reads local phone rows only while a user is actively searching. No disk cache. */
internal object ContactSearch{
    fun allowed(context:Context)=context.checkSelfPermission(Manifest.permission.READ_CONTACTS)==PackageManager.PERMISSION_GRANTED
    fun find(context:Context,query:String,signal:CancellationSignal,excluded:(PhoneHit)->Boolean={false}):List<PhoneHit>{
        signal.throwIfCanceled()
        if(!allowed(context)||query.trim().length<2)return emptyList()
        val matches=SearchSources.TopContacts(query,excluded=excluded)
        context.contentResolver.query(Phone.CONTENT_URI,
            arrayOf(Phone.DISPLAY_NAME_PRIMARY,Phone.NUMBER),null,null,null,signal)?.use{cursor->
            var scanned=0
            while(cursor.moveToNext()&&scanned++<20_000){
                signal.throwIfCanceled()
                val hit=PhoneHit(cursor.getString(0).orEmpty(),cursor.getString(1).orEmpty())
                matches.offer(hit)
            }
        }
        signal.throwIfCanceled()
        return matches.results()
    }
}
