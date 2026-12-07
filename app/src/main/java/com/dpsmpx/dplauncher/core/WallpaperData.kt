// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

enum class SceneValueSource{TIME,TIME_SECONDS,DATE,BATTERY,CHARGING,NOTIFICATION_COUNT,NOTIFICATIONS}
data class SceneValue(val source:SceneValueSource,val x:Float,val y:Float,val w:Float,val h:Float,val color:Int,val rows:Int)
object WallpaperDataPolicy{
    fun privateAllowed(optIn:Boolean,permission:Boolean,homeFocused:Boolean,locked:Boolean)=
        optIn&&permission&&homeFocused&&!locked
    fun safeText(value:String,limit:Int=96):String{
        val out=value.filter{!it.isISOControl()&&Character.getType(it)!=Character.FORMAT.toInt()}.take(limit)
        return if(out.lastOrNull()?.isHighSurrogate()==true)out.dropLast(1) else out
    }
}
/** Integer partition: every pixel belongs to exactly one complete cell, including the last row/column. */
data class MatrixGrid(val width:Int,val height:Int,val columns:Int,val rows:Int){
    fun left(col:Int)=(col.toLong()*width/columns).toInt()
    fun top(row:Int)=(row.toLong()*height/rows).toInt()
    companion object{
        const val MAX_CELLS=4096
        fun fit(w:Int,h:Int):MatrixGrid{
            require(w>0&&h>0)
            val columns=(if(w<=h)32 else (32.0*w/h).toInt()).coerceIn(1,minOf(w,80))
            val rows=(columns.toDouble()*h/w*.56).toInt().coerceIn(1,minOf(h,MAX_CELLS/columns,120))
            return MatrixGrid(w,h,columns,rows)
        }
    }
}
