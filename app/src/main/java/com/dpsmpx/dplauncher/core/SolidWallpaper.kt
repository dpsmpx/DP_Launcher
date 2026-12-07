// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import java.util.Locale
import kotlin.math.pow

object SolidWallpaper{
    private val hex=Regex("#[0-9a-fA-F]{6}")
    val defaults=listOf("#000000","#FFFFFF","#808080","#263238","#F5F5DC","#1565C0",
        "#00796B","#2E7D32","#C62828","#EF6C00","#6A1B9A","#F9A825")
    fun parse(value:String):Int{
        require(hex.matches(value)){"Expected #RRGGBB"}
        return (0xff000000L or value.substring(1).toLong(16)).toInt()
    }
    fun format(color:Int)=String.format(Locale.ROOT,"#%06X",color and 0xffffff)
    fun darkText(color:Int):Boolean{
        fun linear(channel:Int):Double{
            val c=channel/255.0
            return if(c<=0.04045)c/12.92 else ((c+0.055)/1.055).pow(2.4)
        }
        val l=0.2126*linear((color ushr 16) and 255)+0.7152*linear((color ushr 8) and 255)+0.0722*linear(color and 255)
        // Choose the higher WCAG contrast of opaque black and white.
        return l>=0.1791287847
    }
}
