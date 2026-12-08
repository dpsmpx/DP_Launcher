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
    fun find(context:Context,query:String,signal:CancellationSignal):List<PhoneHit>{
        signal.throwIfCanceled()
        if(!allowed(context)||query.trim().length<2)return emptyList()
        val matches=ArrayList<Pair<Int,PhoneHit>>()
        val seen=HashSet<Pair<String,String>>()
        context.contentResolver.query(Phone.CONTENT_URI,
            arrayOf(Phone.DISPLAY_NAME_PRIMARY,Phone.NUMBER),null,null,null,signal)?.use{cursor->
            var scanned=0
            while(cursor.moveToNext()&&scanned++<20_000){
                signal.throwIfCanceled()
                val hit=PhoneHit(cursor.getString(0).orEmpty(),cursor.getString(1).orEmpty())
                val number=SearchSources.dialNumber(hit.number) ?: continue
                val rank=SearchSources.rank(hit,query) ?: continue
                if(seen.add(hit.name to number))matches.add(rank to hit)
            }
        }
        signal.throwIfCanceled()
        return matches.sortedWith(compareBy<Pair<Int,PhoneHit>>({it.first},{it.second.name},{it.second.number})).take(30).map{it.second}
    }
}
