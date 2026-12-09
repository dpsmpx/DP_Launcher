// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import com.dpsmpx.dplauncher.core.WallpaperDsl

/** Static, local-only thumbnail. Never reads notifications, battery, clock or private live data. */
internal object WallpaperScriptThumbnails{
    fun render(context:Context,script:WallpaperLibrary.Script):Bitmap?{
        if(Thread.currentThread().isInterrupted)return null
        val scene=WallpaperDsl.parse(script.source)
        val assets=linkedMapOf<Int,Bitmap>()
        var result:Bitmap?=null
        try{
            for(slot in scene.imageSlots){
                if(Thread.currentThread().isInterrupted)return null
                DslImageStore.load(context,slot,script.id)?.let{assets[slot]=it}
            }
            val bitmap=Bitmap.createBitmap(120,160,Bitmap.Config.ARGB_8888)
            result=bitmap
            val config=DpWallpaperSettings.read(context).copy(still=true,solidColor=null)
            DpWallpaperRenderer().draw(Canvas(bitmap),config,0L,scene,assets)
            return bitmap.also{result=null}
        }finally{
            assets.values.forEach{it.recycle()}
            result?.recycle()
        }
    }
}
