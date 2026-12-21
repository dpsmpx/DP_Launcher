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
            assertEquals(reference.count{it.value.size>1},timing.aliasPackages)
            assertTrue("The personal scope map should be published without copying",timing.reusedGroups)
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
                    "other_us=${(scanNs-accounted)/1000} alias_packages=${timing.aliasPackages} reused_groups=${timing.reusedGroups}")
        }
        // Separate classification probe, outside the three scan samples.
        // Include a known positive control even if F-Droid is not installed.
        if(phase=="installed"){
            // Independent experiment after existing scan measurements. Bound the
            // label workload even for the optional 2000-package fixture.
            val labelItems=catalog.scan(false).apps.values.map{it.first()}.take(200)
            assertTrue(labelItems.size>=2)
            CatalogLabelTrial.compare(labelItems){sample,workers,apps,wall,cpu,pss->
                android.util.Log.i("DPLauncherCatalogScale",
                    "run_id=$runId phase=label_trial fixture_packages=$count sample=$sample workers=$workers apps=$apps "+
                        "wall_us=${wall/1000} cpu_valid=${cpu!=null} cpu_us=${(cpu ?: 0L)/1000} process_pss_kib=$pss exact=true")
            }
            val names=(launcher.getActivityList(null,user)
                .filter{it.user==user&&it.componentName.packageName!=ctx.packageName}
                .map{it.componentName.packageName}+"org.fdroid.fdroid").distinct()
            assertTrue(names.containsAll(expected))
            OfflineCategories.open(ctx).use{db->
                OfflineCategories.clearCache()
                fun probe(kind:String):OfflineCategories.BatchResult{
                    val cpuStart=Debug.threadCpuTimeNanos()
                    val start=SystemClock.elapsedRealtimeNanos()
                    val result=db.findAll(names)
                    val elapsed=SystemClock.elapsedRealtimeNanos()-start
                    val cpuEnd=Debug.threadCpuTimeNanos()
                    val validCpu=cpuStart>=0&&cpuEnd>=cpuStart
                    assertTrue(result.stats.available)
                    assertEquals(names.size,result.stats.packages)
                    assertEquals(0,result.stats.singleQueries)
                    assertNotNull(result.matches["org.fdroid.fdroid"])
                    assertTrue(result.matches.keys.none{it in expected})
                    val identities=java.util.IdentityHashMap<OfflineCategory,Boolean>()
                    for(category in result.matches.values)identities[category]=true
                    val runtime=Runtime.getRuntime()
                    val heap=runtime.totalMemory()-runtime.freeMemory()
                    android.util.Log.i("DPLauncherCatalogScale",
                        "run_id=$runId phase=category_lookup fixture_packages=$count kind=$kind "+
                            "packages=${names.size} matches=${result.matches.size} "+
                            "distinct_values=${result.matches.values.toSet().size} distinct_objects=${identities.size} "+
                            "batch_queries=${result.stats.batchQueries} single_queries=${result.stats.singleQueries} "+
                            "elapsed_us=${elapsed/1000} cpu_valid=$validCpu "+
                            "cpu_us=${if(validCpu)(cpuEnd-cpuStart)/1000 else 0} "+
                            "java_heap_bytes=$heap process_pss_kib=${Debug.getPss()}")
                    return result
                }
                val cold=probe("cold")
                assertEquals((names.size+127)/128,cold.stats.batchQueries)
                val warm=probe("warm")
                assertEquals(cold.matches,warm.matches)
                if(names.size<=2048)assertEquals(0,warm.stats.batchQueries)
                // Independently check every package via the existing single
                // SQL path, after timing and without reusing batch cache.
                OfflineCategories.clearCache()
                val reference=names.mapNotNull{pkg->db.find(pkg)?.let{pkg to it}}.toMap()
                assertEquals(reference,cold.matches)
                OfflineCategories.clearCache()
            }
        }
    }
}
