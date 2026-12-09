// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

internal object WallpaperQaFixtures{
    fun png():ByteArray{
        val bitmap=android.graphics.Bitmap.createBitmap(4,4,android.graphics.Bitmap.Config.ARGB_8888)
        return try{
            bitmap.eraseColor(android.graphics.Color.MAGENTA)
            java.io.ByteArrayOutputStream().use{out->
                check(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out));out.toByteArray()
            }
        }finally{bitmap.recycle()}
    }
}
