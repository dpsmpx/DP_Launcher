// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

data class SceneGrid(val columns:Int,val rows:Int){
    init{require(columns in 1..80&&rows in 1..120&&columns*rows<=4096)}
    fun x(value:Float)=(value*columns).roundToInt().toFloat()/columns
    fun y(value:Float)=(value*rows).roundToInt().toFloat()/rows
    fun fit(w:Int,h:Int):MatrixGrid{
        val c=columns.coerceAtMost(w);val r=rows.coerceAtMost(h)
        return MatrixGrid(w,h,c,r)
    }
}
data class SceneTextStyle(
    val size:Float?=null,val align:String="left",val valign:String="center",
    val font:String="mono",val weight:String="normal",val spacing:Float=1f,
    val overflow:String="ellipsis",val format:String="raw",val template:String="{value}"
){
    private companion object{
        val dateFormats=setOf("yyyy-MM-dd","dd.MM.yyyy","dd/MM/yyyy","MM/dd/yyyy","dd MMM","EEE, dd MMM","EEEE","MMMM","dd","yyyy")
        val clockFormats=setOf("HH:mm","H:mm","hh:mm a","h:mm a","HH","mm","a")
        val secondFormats=clockFormats+setOf("HH:mm:ss","H:mm:ss","hh:mm:ss a","h:mm:ss a","ss")
        val placeholder=Regex("\\{(value|index)\\}")
    }
    fun validate(source:SceneValueSource){
        require(size==null||size.isFinite()&&size in .005f..0.5f)
        require(align in setOf("left","center","right")&&valign in setOf("top","center","bottom"))
        require(font in setOf("mono","sans","serif")&&weight in setOf("normal","bold","italic","bold_italic"))
        require(spacing.isFinite()&&spacing in .8f..3f&&overflow in setOf("ellipsis","clip","shrink"))
        require(template.length<=160&&template.none{it.isISOControl()||Character.getType(it)==Character.FORMAT.toInt()})
        require(template.replace("{value}","").replace("{index}","").none{it=='{'||it=='}'})
        require(format=="raw"||when(source){
            SceneValueSource.TIME->format in clockFormats
            SceneValueSource.TIME_SECONDS->format in secondFormats
            SceneValueSource.DATE->format in dateFormats
            SceneValueSource.BATTERY->format in setOf("number","percent","pad2")
            SceneValueSource.NOTIFICATION_COUNT->format in setOf("number","pad2")
            SceneValueSource.CHARGING->format in setOf("binary")
            else->false
        })
        if(source==SceneValueSource.TEXT)require(template!="{value}"&&template.isNotBlank())
    }
    fun render(source:SceneValueSource,raw:String,index:Int,conditions:Set<SceneCondition>,locale:Locale):String{
        val value=if(format=="raw")raw else runCatching{
            when(source){
                SceneValueSource.TIME,SceneValueSource.TIME_SECONDS->LocalTime.parse(raw).format(DateTimeFormatter.ofPattern(format,locale))
                SceneValueSource.DATE->LocalDate.parse(raw).format(DateTimeFormatter.ofPattern(format,locale))
                SceneValueSource.BATTERY,SceneValueSource.NOTIFICATION_COUNT->{
                    val n=raw.removeSuffix("%").toInt()
                    when(format){"percent"->"$n%";"pad2"->n.toString().padStart(2,'0');else->n.toString()}
                }
                SceneValueSource.CHARGING->if(SceneCondition.CHARGING in conditions)"1" else "0"
                else->raw
            }
        }.getOrDefault(raw)
        // Expand only the authored template; notification content is never interpreted as syntax.
        return placeholder.replace(template){if(it.groupValues[1]=="value")value else (index+1).toString()}
    }
}
