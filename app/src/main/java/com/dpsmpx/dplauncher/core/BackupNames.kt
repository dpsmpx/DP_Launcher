// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
object BackupNames {
    private val pattern=Regex("dp-launcher-[0-9]{13}-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(json|dpb)")
    fun owned(name:String)=pattern.matches(name)
    fun expired(names:List<String>,keep:Int)=names.filter(::owned).distinct().sortedDescending().drop(keep.coerceIn(1,30))
}
