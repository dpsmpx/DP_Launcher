// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** Null per-folder mask means inherit the global defaults. */
data class FolderAccess(val flat:Boolean,val continuous:Boolean,val row:Boolean){
    fun mask()=(if(flat)1 else 0) or (if(continuous)2 else 0) or (if(row)4 else 0)
    companion object{
        fun resolve(mask:Int?,defaults:FolderAccess):FolderAccess{
            if(mask==null)return defaults
            require(mask in 0..7)
            return FolderAccess(mask and 1!=0,mask and 2!=0,mask and 4!=0)
        }
    }
}
