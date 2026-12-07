// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test
class WallpaperConditionTest{
    @Test fun conditionInputsAndUnknownFailClosed(){
        assertTrue(SceneCondition.fromInputs(null,null,null,null).isEmpty())
        assertEquals(setOf(SceneCondition.DAY,SceneCondition.LOW_BATTERY,SceneCondition.CHARGING,SceneCondition.HAS_NOTIFICATIONS),
            SceneCondition.fromInputs(6,20,true,1))
        assertEquals(setOf(SceneCondition.NIGHT,SceneCondition.ON_BATTERY,SceneCondition.NO_NOTIFICATIONS),
            SceneCondition.fromInputs(18,21,false,0))
        assertTrue(SceneCondition.fromInputs(24,-1,null,-1).isEmpty())
    }
    @Test fun conditionalCommandsShareOriginalBudgets(){
        val header="DPW 1\nbackground #000000 #000000\n"
        val scene=WallpaperDsl.parse(header+"matrix\nwhen low_battery circle .5 .5 .1 #ffffff\nwhen charging image 1 .5 .5 .2 .2 1\nwhen day particles 2 .5 .5 .02 #ffffff .1 .1 4\nwhen has_notifications value notifications 0 0 1 .4 #ffffff 4")
        assertEquals(listOf(SceneCondition.LOW_BATTERY,SceneCondition.CHARGING,SceneCondition.DAY,SceneCondition.DAY),scene.shapes.map{it.condition})
        assertEquals(SceneCondition.HAS_NOTIFICATIONS,scene.values.single().condition)
        assertEquals(setOf(SceneValueSource.BATTERY,SceneValueSource.CHARGING,SceneValueSource.TIME,SceneValueSource.NOTIFICATION_COUNT,SceneValueSource.NOTIFICATIONS),scene.dataSources)
        for(bad in listOf("when unknown circle .5 .5 .1 #ffffff","when day matrix","when day when night circle .5 .5 .1 #ffffff","when day"))
            assertTrue(bad,runCatching{WallpaperDsl.parse(header+bad)}.isFailure)
        assertTrue(runCatching{WallpaperDsl.parse(header+"when day particles 32 .5 .5 .01 #ffffff .1 .1 4\n".repeat(2)+"when night circle .5 .5 .1 #ffffff")}.isFailure)
    }
    @Test fun refreshCadence(){
        assertEquals(59_000L,WallpaperDataPolicy.refreshDelay(setOf(SceneValueSource.TIME),false,false,1000L))
        assertEquals(1000L,WallpaperDataPolicy.refreshDelay(setOf(SceneValueSource.TIME_SECONDS),false,false,1000L))
        assertEquals(1000L,WallpaperDataPolicy.refreshDelay(setOf(SceneValueSource.NOTIFICATIONS),true,false,1000L))
        assertEquals(60_000L,WallpaperDataPolicy.refreshDelay(setOf(SceneValueSource.TIME_SECONDS),true,true,1000L))
    }
}
