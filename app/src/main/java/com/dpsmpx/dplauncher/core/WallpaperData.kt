// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

enum class SceneValueSource{TIME,TIME_SECONDS,DATE,BATTERY,CHARGING,NOTIFICATION_COUNT,NOTIFICATIONS,TEXT,NEXT_ALARM}
data class SceneValue(val source:SceneValueSource,val x:Float,val y:Float,val w:Float,val h:Float,val color:Int,val rows:Int,val condition:SceneCondition?=null,val style:SceneTextStyle=SceneTextStyle())
/** Declarative level-triggered conditions; unknown/unconsented input never matches. */
enum class SceneCondition(val source:SceneValueSource){
    DAY(SceneValueSource.TIME),NIGHT(SceneValueSource.TIME),
    CHARGING(SceneValueSource.CHARGING),ON_BATTERY(SceneValueSource.CHARGING),
    LOW_BATTERY(SceneValueSource.BATTERY),
    HAS_NOTIFICATIONS(SceneValueSource.NOTIFICATION_COUNT),NO_NOTIFICATIONS(SceneValueSource.NOTIFICATION_COUNT);
    companion object{
        fun fromInputs(hour:Int?,battery:Int?,charging:Boolean?,notificationCount:Int?):Set<SceneCondition>{
            val result=linkedSetOf<SceneCondition>()
            if(hour!=null&&hour in 0..23)result.add(if(hour in 6..17)DAY else NIGHT)
            if(battery!=null&&battery in 0..20)result.add(LOW_BATTERY)
            if(charging!=null)result.add(if(charging)CHARGING else ON_BATTERY)
            if(notificationCount!=null&&notificationCount>=0)result.add(if(notificationCount>0)HAS_NOTIFICATIONS else NO_NOTIFICATIONS)
            return result
        }
    }
}
data class SceneDataSnapshot(val values:Map<SceneValueSource,List<String>> = emptyMap(),val conditions:Set<SceneCondition> = emptySet())
object WallpaperDataPolicy{
    fun clock(s:Set<SceneValueSource>)=SceneValueSource.TIME in s||SceneValueSource.TIME_SECONDS in s||
        SceneValueSource.DATE in s||SceneValueSource.NEXT_ALARM in s
    fun battery(s:Set<SceneValueSource>)=SceneValueSource.BATTERY in s||SceneValueSource.CHARGING in s
    fun notifications(s:Set<SceneValueSource>)=SceneValueSource.NOTIFICATIONS in s||SceneValueSource.NOTIFICATION_COUNT in s
    fun refreshDelay(sources:Set<SceneValueSource>,privateHome:Boolean,powerSave:Boolean,wallClockMs:Long):Long{
        if(powerSave)return 60_000L
        if(SceneValueSource.TIME_SECONDS in sources||
            privateHome&&(SceneValueSource.NOTIFICATIONS in sources||SceneValueSource.NOTIFICATION_COUNT in sources))return 1000L
        // Minute boundaries, not a free-running one-second loop for static fields.
        return 60_000L-Math.floorMod(wallClockMs,60_000L)
    }
    fun privateAllowed(optIn:Boolean,permission:Boolean,homeFocused:Boolean,locked:Boolean)=
        optIn&&permission&&homeFocused&&!locked
    fun safeText(value:String,limit:Int=96):String{
        require(limit>=0)
        if(limit==0)return ""
        val out=StringBuilder(minOf(value.length,limit))
        for(c in value){
            if(c.isISOControl()||Character.getType(c)==Character.FORMAT.toInt())continue
            out.append(c)
            if(out.length==limit)break
        }
        if(out.lastOrNull()?.isHighSurrogate()==true)out.setLength(out.length-1)
        return out.toString()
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

// UI-thread cache only for non-private system samples. Broadcasts, lifecycle
// and consent changes invalidate it; TTL is a fallback if a signal was missed.
internal class WallpaperPublicSample<T:Any>(private val ttlMs:Long=15_000L){
    init{require(ttlMs>0)}
    private var value:T?=null
    private var sampledAt=0L
    fun get(now:Long,load:()->T?):T?{
        val previous=value
        if(previous!=null&&now>=sampledAt&&now-sampledAt<ttlMs)return previous
        return load().also{value=it;sampledAt=now}
    }
    fun clear(){value=null;sampledAt=0L}
}
