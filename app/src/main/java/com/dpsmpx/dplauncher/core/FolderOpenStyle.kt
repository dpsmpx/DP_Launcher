// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** Open-folder appearance only, never the desktop folder panel or icon. */
data class FolderOpenStyle(val color:Int=0xff202a34.toInt(),val opacity:Int=16,val outline:Boolean=true){
    fun valid()=(color ushr 24)==255&&opacity in 0..100
    fun fillArgb():Int=(((opacity*255+50)/100) shl 24) or (color and 0xffffff)
    companion object{
        val DEFAULT=FolderOpenStyle()
        fun parseColor(raw:String):Int?{
            val value=raw.trim().removePrefix("#")
            if(value.length!=6||value.any{it !in '0'..'9'&&it.lowercaseChar() !in 'a'..'f'})return null
            return value.toIntOrNull(16)?.or(0xff000000.toInt())
        }
    }
}

internal enum class FolderOpenPosition(val before:Int,val body:Int,val after:Int){
    BOTTOM(2,2,0),CENTER(1,2,1),TOP(0,2,2),FULL(0,4,0);
    fun fitting(available:Int,minimum:Int)=if(this!=FULL&&available/2<minimum)FULL else this
    companion object{
        fun fromStored(raw:String?)=entries.firstOrNull{it.name==raw} ?: BOTTOM
    }
}
