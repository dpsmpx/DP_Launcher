// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.pm.ApplicationInfo
import org.junit.Assert.*
import org.junit.Test

class CatalogMetadataProjectionTest{
    private data class App(val pkg:String,val label:String,val category:Int=ApplicationInfo.CATEGORY_UNDEFINED)
    private fun labels(ru:Boolean=false)=CatalogCategoryLabels(ru){id->
        when(id){R.string.games->"Games";R.string.media->"Media";else->"res:$id"}
    }
    private fun project(apps:Map<String,List<App>>,matches:Map<String,OfflineCategory> = emptyMap(),
        label:(App)->String={it.label},category:(App)->Int={it.category},
        check:()->Unit={},measure:Boolean=false,clock:()->Long={error("unexpected timing read")},ru:Boolean=false,
        cpu:CatalogMetadataProjection.CpuClock?=null)=
        CatalogMetadataProjection.project(apps,matches,labels(ru),{it.pkg},label,category,check,measure,clock,cpu)

    @Test fun startupCountsOnlyLabelCpuAndIncludesLabelFallback(){
        val app=App("org.example","Example")
        val times=listOf(40L,50L,200L,212L).iterator()
        val output=project(linkedMapOf("app:one" to listOf(app),"app:two" to listOf(app)),
            label={error("fallback")},measure=true,clock={0},cpu={times.next()})
        assertEquals(22L,output.detail?.labelCpuNs)
        assertEquals(2,output.detail?.labelFailures)
        assertFalse(times.hasNext())
    }

    @Test fun invalidLabelCpuDropsTheEntireAggregate(){
        val app=App("org.example","Example")
        for(last in listOf(59L,-1L)){
            val times=listOf(40L,50L,60L,last).iterator()
            val output=project(linkedMapOf("app:one" to listOf(app),"app:two" to listOf(app)),
                measure=true,clock={0},cpu={times.next()})
            assertNull(output.detail?.labelCpuNs)
            assertEquals(2,output.items.size)
        }
    }

    @Test fun ordinaryRefreshAndEmptyScanSkipCpuReads(){
        val never=CatalogMetadataProjection.CpuClock{error("unwanted CPU read")}
        val app=App("org.example","Example")
        assertNull(project(mapOf("app:one" to listOf(app)),cpu=never).detail)
        assertNull(project(emptyMap(),measure=true,cpu=never).detail?.labelCpuNs)
    }

    @Test fun unmeasuredColdCatalogMatchesMeasuredOutputWithoutClockReads(){
        val apps=(1..200).associate { "app:$it" to listOf(App("org.example.$it","Item $it",ApplicationInfo.CATEGORY_GAME)) }
        val matches=mapOf("org.example.50" to OfflineCategory("tools","Tools","Инструменты"))
        val measured=project(apps,matches,label={if(it.pkg=="org.example.5")error("missing") else it.label},
            measure=true,clock={0},cpu={0})
        val plain=project(apps,matches,label={if(it.pkg=="org.example.5")error("missing") else it.label},
            cpu={error("unexpected CPU read")})
        assertEquals(200,measured.detail?.apps)
        assertEquals(1,measured.detail?.labelFailures)
        assertNull(plain.detail)
        assertEquals(measured.items,plain.items)
    }

    @Test fun offlineMatchSkipsPlatformCategoryRead(){
        val app=App("org.example","Example")
        val result=project(linkedMapOf("app:org.example" to listOf(app)),
            mapOf(app.pkg to OfflineCategory("games","Games","Игры")),
            category={error("platform category must not be read")})
        assertEquals("games",result.items.single().categoryKey)
        assertEquals("Games",result.items.single().category)
        assertNull(result.detail)
    }
    @Test fun fallbackAndAbsentCategoryMatchPreviousSemantics(){
        val games=App("org.game","Game",ApplicationInfo.CATEGORY_GAME)
        val unknown=App("org.other","Other")
        var reads=0
        val result=project(linkedMapOf("app:g" to listOf(games),"app:o" to listOf(unknown)),
            category={reads++;it.category})
        assertEquals(2,reads)
        assertEquals(listOf("games",null),result.items.map{it.categoryKey})
        assertEquals(listOf("Game","Other"),result.items.map{it.label})
    }
    @Test fun primaryActivityAndProfileLabelsRemainIndependent(){
        val a=App("org.same","Personal")
        val b=App("org.same","Work")
        val apps=linkedMapOf("app:p" to listOf(a,a.copy(label="Secondary")),"profile:w" to listOf(b))
        val matches=mapOf(a.pkg to OfflineCategory("tools","Tools","Инструменты"))
        val result=project(apps,matches,ru=true)
        assertEquals(apps.keys.toList(),result.items.map{it.id})
        assertEquals(listOf("Personal","Work"),result.items.map{it.label})
        assertTrue(result.items.all{it.category=="Инструменты"&&it.categoryKey=="tools"})
        assertEquals("Changed",project(mapOf("app:p" to listOf(a.copy(label="Changed"))),matches).items.single().label)
    }
    @Test fun labelExceptionFallsBackAndMeasuredCountsAreSeparate(){
        var time=0L
        val a=App("org.bad","Bad")
        val b=App("org.good","Good")
        val result=project(linkedMapOf("app:a" to listOf(a),"app:b" to listOf(b)),
            mapOf(b.pkg to OfflineCategory("tools","Tools","Инструменты")),
            label={if(it===a)error("unavailable label")else it.label},
            measure=true,clock={time.also{time+=10}})
        assertEquals(listOf(a.pkg,b.label),result.items.map{it.label})
        assertEquals(CatalogMetadataProjection.Detail(2,1,1,20,20),result.detail)
    }
    @Test fun checkpointCancellationDoesNotPublishPartialResult(){
        val a=App("org.a","A")
        var checkpoints=0
        var labels=0
        try{
            project(linkedMapOf("app:a" to listOf(a),"app:b" to listOf(a)),
                label={labels++;it.label},check={if(++checkpoints==2)throw IllegalStateException("superseded")})
            fail("expected cancellation")
        }catch(e:IllegalStateException){assertEquals("superseded",e.message)}
        assertEquals(1,labels)
    }
    @Test fun emptyScanDoesNotReadLabelsCategoriesOrClock(){
        var checkpoints=0
        val result=project(emptyMap(),label={error("label")},category={error("category")},
            check={checkpoints++},measure=true)
        assertEquals(emptyList<Any>(),result.items)
        assertEquals(CatalogMetadataProjection.Detail(0,0,0,0,0),result.detail)
        assertEquals(1,checkpoints)
    }
}
