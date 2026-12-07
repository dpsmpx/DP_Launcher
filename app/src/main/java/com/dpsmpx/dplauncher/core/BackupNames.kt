// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
object BackupNames {
    private val pattern=Regex("dp-launcher-[0-9]{13}-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(json|dpb)")
    fun owned(name:String)=pattern.matches(name)
    fun timestamp(name:String):Long?=if(owned(name))name.substring(12,25).toLongOrNull()else null
    fun listed(names:List<String>):List<String>{
        val counts=names.filter(::owned).groupingBy{it}.eachCount()
        return counts.keys.filter{counts[it]==1}.sortedDescending()
    }
    fun expired(names:List<String>,keep:Int)=names.filter(::owned).distinct().sortedDescending().drop(keep.coerceIn(1,30))
    /** The just-written verified copy is protected even when the device clock moved backwards.
     * Ambiguous names are neither deleted nor used as a replacement for a known-good retained copy.
     */
    fun expiredKeeping(names:List<String>,keep:Int,protected:String):List<String>{
        val safe=listed(names)
        require(protected in safe)
        return safe.filterNot{it==protected}.drop(keep.coerceIn(1,30)-1)
    }
}
