// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.os.Build
import android.os.Debug
import android.os.Process
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.ProfileIdentity
import com.dpsmpx.dplauncher.core.ProfileScanState
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Real independently installed fixture packages. No workspace or HOME mutation. */
@RunWith(AndroidJUnit4::class)
class InstalledCatalogScaleTest {
    @Test fun measureInstalledPackages() {
        val args=InstrumentationRegistry.getArguments()
        val raw=args.getString("dpCatalogScaleCount")
        assumeTrue(raw!=null)
        val count=requireNotNull(raw).toInt()
        val phase=args.getString("dpCatalogScalePhase")
        val runId=requireNotNull(args.getString("dpCatalogScaleRunId"))
        assertTrue(runId.matches(Regex("[a-zA-Z0-9]{1,64}")))
        assertTrue(count in setOf(0,50,200,500,2000))
        assertTrue(if(count==0)phase in setOf("baseline","recovered") else phase=="installed")
        assertEquals("true",args.getString("dpDisposable"))
        assertTrue(Build.HARDWARE in listOf("ranchu","goldfish")||Build.FINGERPRINT.startsWith("generic"))
        val user=Process.myUserHandle()
        assertEquals(android.os.UserHandle.getUserHandleForUid(0),user)
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val launcher=ctx.getSystemService(LauncherApps::class.java)
        val catalog=ProfileCatalog(ctx,launcher)
        val prefix="com.dpsmpx.dplauncher.qascale."
        val expected=(1..count).map{prefix+"p"+it.toString().padStart(4,'0')}.toSet()
        repeat(3){index->
            val directStart=SystemClock.elapsedRealtimeNanos()
            val activities=launcher.getActivityList(null,user)
            val directUs=(SystemClock.elapsedRealtimeNanos()-directStart)/1000
            val reference=activities.filter{it.user==user&&it.componentName.packageName!=ctx.packageName}
                .groupBy{ProfileIdentity.PERSONAL+it.componentName.packageName}
                .mapValues{(_,items)->items.map{it.componentName.className}.sorted()}
            val timings=mutableListOf<ProfileCatalog.ScopeTiming>()
            val start=SystemClock.elapsedRealtimeNanos()
            val scan=catalog.scan(false){timings.add(it)}
            val scanNs=SystemClock.elapsedRealtimeNanos()-start
            val scanUs=scanNs/1000
            assertEquals("One successful personal scope",1,timings.size)
            val timing=timings.single()
            assertEquals(ProfileIdentity.PERSONAL,timing.scope)
            assertTrue(timing.queryNs>=0&&timing.groupingNs>=0&&timing.sortNs>=0&&timing.publishNs>=0)
            val accounted=timing.queryNs+timing.groupingNs+timing.sortNs+timing.publishNs
            assertTrue("Subphases must fit their enclosing scan",accounted<=scanNs)
            assertEquals(ProfileScanState.READY,scan.summary.personal)
            assertFalse(scan.summary.enumerationFailed)
            assertFalse(scan.summary.secondaryEnabled)
            assertEquals(setOf(ProfileIdentity.PERSONAL),scan.authoritativeScopes)
            assertEquals(reference,scan.apps.mapValues{(_,items)->items.map{it.componentName.className}})
            val fixtures=scan.apps.filterKeys{it.startsWith(ProfileIdentity.PERSONAL+prefix)}
            assertEquals(expected,fixtures.keys.map{it.removePrefix(ProfileIdentity.PERSONAL)}.toSet())
            for((id,items) in fixtures){
                val info=items.single()
                assertEquals(user,info.user)
                assertEquals("android.app.Activity",info.componentName.className)
                assertTrue((info.applicationInfo.flags and ApplicationInfo.FLAG_TEST_ONLY)!=0)
                assertEquals("DP Scale "+id.substringAfterLast('.'),info.label.toString())
            }
            val totalActivities=scan.apps.values.sumOf{it.size}
            android.util.Log.i("DPLauncherCatalogScale",
                "run_id=$runId phase=$phase sample=${index+1} fixture_packages=$count personal_packages=${scan.apps.size} "+
                    "launchable_activities=$totalActivities direct_query_us=$directUs scan_us=$scanUs "+
                    "process_pss_kib=${Debug.getPss()} "+
                    "platform_query_us=${timing.queryNs/1000} grouping_us=${timing.groupingNs/1000} "+
                    "sort_us=${timing.sortNs/1000} publish_us=${timing.publishNs/1000} "+
                    "other_us=${(scanNs-accounted)/1000}")
        }
    }
}
