// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** Keep the command field and contact actions usable when labels become wide. */
internal object SearchLayoutPolicy{
    fun stack(widthDp:Int,fontScale:Float):Boolean{
        if(widthDp<=0||!fontScale.isFinite()||fontScale<=0f)return true
        // Longest prefix (shortcuts/) + padding + useful minimum query width.
        val commandWidth=10*16f*.65f*fontScale+32f+160f
        return fontScale>=1.5f||widthDp<commandWidth
    }
}
