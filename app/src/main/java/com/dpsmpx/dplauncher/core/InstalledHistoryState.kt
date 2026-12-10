// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** A baseline is recorded only after HOME actually starts, never at download time. */
internal data class ObservedVersion(val code:Long,val name:String){
    fun valid()=code in 1..Int.MAX_VALUE.toLong()&&UpdatePolicy.validTag("v"+name)
}
internal data class InstalledHistoryState(val current:ObservedVersion?,val previous:ObservedVersion?){
    fun observe(version:ObservedVersion):InstalledHistoryState{
        require(version.valid())
        val old=current?.takeIf{it.valid()}
        return when{
            old==null->InstalledHistoryState(version,null)
            old.code==version.code&&old.name==version.name->InstalledHistoryState(version,previous?.takeIf{it.valid()&&it.code<version.code})
            old.code<version.code->InstalledHistoryState(version,old)
            else->InstalledHistoryState(version,null)
        }
    }
}
