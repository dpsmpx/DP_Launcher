// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test

class NotificationProjectionTest{
    private data class Item(val id:Int,val pkg:String,val time:Long,val eligible:Boolean,val visible:Boolean)
    @Test fun boundedProjectionMatchesFullStableSortAndCounts(){
        val items=(0 until 2000).map{Item(it,"pkg."+it%11,(it%19).toLong(),it%7!=0,it%5!=0)}
        for(badges in listOf(false,true))for(wallpaper in listOf(false,true)){
            val result=NotificationProjection.collect(items.asSequence(),badges,wallpaper,
                {it.eligible},{it.pkg},{it.visible},{it.time})
            val eligible=items.filter{it.eligible}
            val visible=eligible.filter{it.visible}
            assertEquals(if(badges)eligible.groupingBy{"app:"+it.pkg}.eachCount() else emptyMap<String,Int>(),result.counts)
            assertEquals(if(wallpaper)visible.size else 0,result.visibleCount)
            assertEquals(if(wallpaper)visible.sortedByDescending{it.time}.take(8) else emptyList<Item>(),result.recent)
        }
    }
    @Test fun bothNotificationSourcesRequireCurrentConnectionAndGrant(){
        for(connected in listOf(false,true))for(granted in listOf(false,true))
        for(mode in listOf(null,"OFF","DOT","COUNT","invalid","count"))for(wallpaper in listOf(false,true)){
            val options=NotificationReadOptions.resolve(connected,granted,mode,wallpaper)
            assertEquals(connected&&granted&&(mode=="DOT"||mode=="COUNT"),options.badges)
            assertEquals(connected&&granted&&wallpaper,options.wallpaper)
            assertEquals(options.badges||options.wallpaper,options.active)
        }
    }
    @Test fun lateCallbacksCannotClearOrOwnReplacementConnection(){
        val sessions=NotificationSession<Any>()
        val first=Any();val next=Any()
        assertNull(sessions.owner);assertFalse(sessions.disconnect(first))
        sessions.connect(first);assertTrue(sessions.owns(first))
        sessions.connect(next);assertFalse(sessions.owns(first))
        assertFalse(sessions.disconnect(first));assertSame(next,sessions.owner)
        assertTrue(sessions.disconnect(next));assertNull(sessions.owner)
        assertFalse(sessions.disconnect(next))
        sessions.connect(first);assertTrue(sessions.owns(first))
    }
    @Test fun sessionUsesIdentityNotValueEquality(){
        data class Listener(val id:Int)
        val a=Listener(1);val b=Listener(1)
        val sessions=NotificationSession<Listener>()
        sessions.connect(a)
        assertEquals(a,b);assertFalse(sessions.owns(b));assertFalse(sessions.disconnect(b))
        assertSame(a,sessions.owner)
    }
    @Test fun disabledAndExcludedFieldsAreNeverRead(){
        val excluded=Item(1,"secret",1,false,true)
        val hidden=Item(2,"hidden",2,true,false)
        val shown=Item(3,"shown",3,true,true)
        val result=NotificationProjection.collect(sequenceOf(excluded,hidden,shown),false,true,
            {it.eligible},{error("badge lookup disabled")},{assertTrue(it.eligible);it.visible},
            {assertEquals(shown,it);it.time})
        assertEquals(listOf(shown),result.recent)
        assertEquals(1,result.visibleCount)
        val badge=NotificationProjection.collect(sequenceOf(excluded,hidden,shown),true,false,
            {it.eligible},{it.pkg},{error("wallpaper disabled")},{error("wallpaper disabled")})
        assertEquals(mapOf("app:hidden" to 1,"app:shown" to 1),badge.counts)
        assertTrue(badge.recent.isEmpty())
        val none=NotificationProjection.collect(sequence<Item>{error("must not iterate")},false,false,
            {error("disabled")},{error("disabled")},{error("disabled")},{error("disabled")})
        assertTrue(none.counts.isEmpty());assertEquals(0,none.visibleCount)
    }
}
