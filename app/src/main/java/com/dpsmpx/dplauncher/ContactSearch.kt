// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.os.CancellationSignal
import android.provider.ContactsContract.CommonDataKinds.Phone
import com.dpsmpx.dplauncher.core.PhoneHit
import com.dpsmpx.dplauncher.core.SearchSources
import com.dpsmpx.dplauncher.core.ContactScanResult
import com.dpsmpx.dplauncher.core.ContactResultLimits

/** Reads local phone rows only while a user is actively searching. No disk cache. */
internal object ContactSearch{
    fun allowed(context:Context)=context.checkSelfPermission(Manifest.permission.READ_CONTACTS)==PackageManager.PERMISSION_GRANTED
    const val SCAN_LIMIT=20_000
    fun find(context:Context,query:String,signal:CancellationSignal,resultLimit:Int=ContactResultLimits.INITIAL,
        excluded:(PhoneHit)->Boolean={false}):ContactScanResult{
        signal.throwIfCanceled()
        check(allowed(context)){"Contacts permission missing"}
        if(query.trim().length<2)return ContactScanResult(emptyList())
        val cursor=context.contentResolver.query(Phone.CONTENT_URI,
            arrayOf(Phone.DISPLAY_NAME_PRIMARY,Phone.NUMBER),null,null,null,signal)
        val result=scan(cursor,query,signal,SCAN_LIMIT,resultLimit,excluded)
        signal.throwIfCanceled()
        check(allowed(context)){"Contacts permission changed"}
        return result
    }
    /** An absent cursor is a provider failure, not a successful empty book.
     * Read at most limit rows and one lookahead; never ask for cursor.count. */
    internal fun scan(cursor:Cursor?,query:String,signal:CancellationSignal,limit:Int=SCAN_LIMIT,
        resultLimit:Int=ContactResultLimits.INITIAL,excluded:(PhoneHit)->Boolean={false}):ContactScanResult{
        return checkNotNull(cursor){"Contacts provider returned no cursor"}.use{source->
            require(limit in 1..SCAN_LIMIT)
            signal.throwIfCanceled()
            val matches=SearchSources.TopContacts(query,limit=resultLimit,excluded=excluded)
            var scanned=0
            while(scanned<limit){
                signal.throwIfCanceled()
                if(!source.moveToNext()){
                    signal.throwIfCanceled()
                    return@use ContactScanResult(matches.results(),moreMatches=matches.moreMatches)
                }
                signal.throwIfCanceled()
                matches.offer(PhoneHit(source.getString(0).orEmpty(),source.getString(1).orEmpty()))
                scanned++
            }
            signal.throwIfCanceled()
            val truncated=source.moveToNext()
            signal.throwIfCanceled()
            ContactScanResult(matches.results(),truncated,matches.moreMatches)
        }
    }
}
