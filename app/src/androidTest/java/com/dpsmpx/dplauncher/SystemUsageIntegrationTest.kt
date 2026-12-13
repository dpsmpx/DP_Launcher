// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SystemUsageIntegrationTest{
    @Test fun disposableUsageAccessReadsRealFixtureAndStopsAfterRevocation(){
        val args=InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("dpDisposable")=="true"&&args.getString("dpCatalogFixture")=="true")
        assertTrue("Refusing AppOps changes on a physical device",
            Build.HARDWARE in listOf("ranchu","goldfish")||Build.FINGERPRINT.startsWith("generic"))
        val inst=InstrumentationRegistry.getInstrumentation()
        val context=inst.targetContext
        val fixture="com.dpsmpx.dplauncher.qacatalog"
        val id="app:$fixture"
        val foreign="profile:999:$fixture"
        val reader=SystemUsage(context)
        val automation=inst.uiAutomation
        fun shell(command:String)=ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command))
            .bufferedReader().use{it.readText().trim()}
        val op="GET_USAGE_STATS"
        val pkg=context.packageName
        val original=shell("appops get $pkg $op")
        // Do not touch unrelated AppOps or guess how to restore an unknown state.
        val matches=Regex("GET_USAGE_STATS:\\s*(allow|ignore|deny|default|foreground)\\b").findAll(original).toList()
        val oldMode=if(matches.size==1)matches.single().groupValues[1]
            else if(original.contains("No operations",ignoreCase=true))"default"
            else error("Unrecognized initial Usage Access mode")
        val component=requireNotNull(context.packageManager.getLaunchIntentForPackage(fixture)?.component)
        assertEquals(fixture,component.packageName)
        fun waitFor(predicate:()->Boolean):Boolean{
            val deadline=SystemClock.elapsedRealtime()+15000L
            do{
                if(predicate())return true
                SystemClock.sleep(200)
            }while(SystemClock.elapsedRealtime()<deadline)
            return false
        }
        try{
            shell("appops set $pkg $op ignore")
            assertTrue("Usage Access was not denied",waitFor{!reader.allowed()})
            assertTrue(reader.read(setOf(id)).isEmpty())
            shell("appops set $pkg $op allow")
            assertTrue("Usage Access was not granted",waitFor{reader.allowed()})
            assertTrue(reader.read(emptySet()).isEmpty())
            assertTrue(reader.read(setOf(foreign)).isEmpty())
            // The test-only catalog package is the only process we stop.
            shell("am force-stop $fixture")
            val startedAt=System.currentTimeMillis()
            val launch=shell("am start -W -n ${component.flattenToString()}")
            assertTrue("Fixture activity launch failed",launch.contains("Status: ok"))
            assertTrue("No fresh real foreground event for the fixture",waitFor{
                val result=reader.read(setOf(id,foreign))
                val stat=result[id]
                result.keys==setOf(id)&&stat!=null&&stat.count>0&&stat.last>=startedAt
            })
            shell("appops set $pkg $op ignore")
            assertTrue("Usage Access was not revoked",waitFor{!reader.allowed()})
            assertTrue("Revoked access must not return cached events",reader.read(setOf(id)).isEmpty())
        }finally{
            try{shell("am force-stop $fixture")}
            finally{
                shell("appops set $pkg $op $oldMode")
                val restored=shell("appops get $pkg $op")
                val expected=Regex("GET_USAGE_STATS:\\s*"+oldMode+"\\b")
                assertTrue("Original Usage Access mode not restored",
                    expected.containsMatchIn(restored)||(oldMode=="default"&&restored.contains("No operations",ignoreCase=true)))
            }
        }
        android.util.Log.i("DPUsageQA","DP_USAGE_ACCESS_FIXTURE_PASS")
    }
}
