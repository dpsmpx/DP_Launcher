// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.pm.LauncherApps
import android.os.Debug
import android.os.Process
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.ProfileIdentity
import com.dpsmpx.dplauncher.core.ProfileScanState
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProfileCatalogTest{
    @Test fun personalScanGroupsLaunchableActivitiesInStableOrder(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val launcher=context.getSystemService(LauncherApps::class.java)
        val user=Process.myUserHandle()

        // Keep the platform query and the app's complete scan separate. These
        // are descriptive emulator measurements, not timing thresholds.
        val directStart=SystemClock.elapsedRealtimeNanos()
        val directActivities=launcher.getActivityList(null,user)
        val directQueryUs=(SystemClock.elapsedRealtimeNanos()-directStart)/1000
        val reference=directActivities
            .filter{it.user==user&&it.componentName.packageName!=context.packageName}
            .groupBy{ProfileIdentity.PERSONAL+it.componentName.packageName}
            .mapValues{(_,items)->items.map{it.componentName.className}.sorted()}

        val catalog=ProfileCatalog(context,launcher)
        val firstStart=SystemClock.elapsedRealtimeNanos()
        val scan=catalog.scan(false)
        val firstScanUs=(SystemClock.elapsedRealtimeNanos()-firstStart)/1000
        assertFalse(scan.summary.secondaryEnabled)
        assertTrue(scan.summary.secondary.isEmpty())
        assertFalse(scan.summary.enumerationFailed)
        assertTrue(scan.summary.personal in listOf(ProfileScanState.READY,ProfileScanState.EMPTY))
        for((id,items) in scan.apps){
            val info=items.first()
            assertFalse(catalog.launchable(info,"app:wrong.package"))
            assertEquals(launcher.isActivityEnabled(info.componentName,info.user),catalog.launchable(info,id))
        }
        assertEquals(reference,scan.apps.mapValues{(_,items)->items.map{it.componentName.className}})

        val repeatStart=SystemClock.elapsedRealtimeNanos()
        val repeated=catalog.scan(false)
        val repeatScanUs=(SystemClock.elapsedRealtimeNanos()-repeatStart)/1000
        val changed=com.dpsmpx.dplauncher.core.ProfileScanPolicy.changedKeys(scan.apps,repeated.apps){a,b->
            a.firstOrNull()?.componentName==b.firstOrNull()?.componentName
        }
        // Compare with the direct result rather than assuming no system package changes.
        val expected=(scan.apps.keys+repeated.apps.keys).filter{id->
            scan.apps[id]?.firstOrNull()?.componentName!=repeated.apps[id]?.firstOrNull()?.componentName
        }.toSet()
        assertEquals(expected,changed)
        assertTrue(scan.authoritativeScopes.all{it==ProfileIdentity.PERSONAL})
        assertFalse(scan.apps.keys.any{it==ProfileIdentity.PERSONAL+context.packageName})

        val packageCount=scan.apps.size
        val activityCount=scan.apps.values.sumOf{it.size}
        assertEquals(reference.size,packageCount)
        assertEquals(reference.values.sumOf{it.size},activityCount)
        assertTrue(activityCount>=packageCount)
        android.util.Log.i("DPLauncherRealCatalog",
            "personal_packages=$packageCount launchable_activities=$activityCount "+
                "direct_query_us=$directQueryUs first_scan_us=$firstScanUs repeat_scan_us=$repeatScanUs "+
                "process_pss_kib=${Debug.getPss()} personal_state=${scan.summary.personal.name} "+
                "authoritative=${ProfileIdentity.PERSONAL in scan.authoritativeScopes}")
    }
}
