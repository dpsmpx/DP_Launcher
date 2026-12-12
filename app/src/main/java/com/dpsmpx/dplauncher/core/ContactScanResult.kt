// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** A bounded local scan may omit later phone rows. No provider data is persisted. */
internal data class ContactScanResult(val hits:List<PhoneHit>,val truncated:Boolean=false,val moreMatches:Boolean=false)

internal object ContactResultLimits{
    const val INITIAL=30
    const val MAX=100
    fun next(current:Int):Int?=if(current in INITIAL until MAX)minOf(current+INITIAL,MAX)else null
}
