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
        val changed=com.dpsmpx.dplauncher.core.ProfileScanPolicy.changedKeys(scan.apps,repeated.apps,::primaryCatalogIconSame)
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
                "authoritative=${ProfileIdentity.PERSONAL in scan.authoritativeScopes} "+
                "controlled_fixture=${ProfileIdentity.PERSONAL+"com.dpsmpx.dplauncher.qacatalog" in scan.apps}")
    }
    /** A real, separately installed APK with two launcher aliases. Never mutate
     * an arbitrary device package or count this one fixture as a scale matrix. */
    @Test fun installedFixturePrimaryComponentChangesAndRecovers(){
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("dpCatalogFixture")=="true")
        assertEquals("true",InstrumentationRegistry.getArguments().getString("dpDisposable"))
        assertTrue(android.os.Build.HARDWARE in listOf("ranchu","goldfish")||
            android.os.Build.FINGERPRINT.startsWith("generic"))
        val inst=InstrumentationRegistry.getInstrumentation()
        val context=inst.targetContext
        val launcher=context.getSystemService(LauncherApps::class.java)
        val catalog=ProfileCatalog(context,launcher)
        val pkg="com.dpsmpx.dplauncher.qacatalog"
        val id=ProfileIdentity.PERSONAL+pkg
        val alpha="$pkg.Alpha"
        val beta="$pkg.Beta"
        fun shell(command:String)=android.os.ParcelFileDescriptor.AutoCloseInputStream(
            inst.uiAutomation.executeShellCommand(command)).bufferedReader().use{it.readText().trim()}
        fun scanExpected(expected:List<String>):ProfileCatalog.Scan{
            val deadline=SystemClock.elapsedRealtime()+15000L
            var last:List<String>
            do{
                val scan=catalog.scan(false)
                last=scan.apps[id].orEmpty().map{it.componentName.className}
                if(last==expected&&scan.summary.personal==ProfileScanState.READY&&
                    ProfileIdentity.PERSONAL in scan.authoritativeScopes)return scan
                SystemClock.sleep(100)
            }while(SystemClock.elapsedRealtime()<deadline)
            throw AssertionError("Fixture expected $expected, observed $last")
        }
        val before=scanExpected(listOf(alpha,beta))
        val oldPrimary=before.apps.getValue(id).first()
        assertTrue(catalog.launchable(oldPrimary,id))
        try{
            val start=SystemClock.elapsedRealtime()
            val disabled=shell("pm disable --user current $pkg/$alpha")
            val after=scanExpected(listOf(beta))
            assertTrue("Primary disable: $disabled",!catalog.launchable(oldPrimary,id))
            assertTrue(catalog.launchable(after.apps.getValue(id).first(),id))
            val changes=com.dpsmpx.dplauncher.core.ProfileScanPolicy.changedKeys(before.apps,after.apps,::primaryCatalogIconSame)
            assertTrue("An unchanged package ID must still invalidate its primary icon",id in changes)
            assertTrue(id in before.apps&&id in after.apps)
            val disableMs=SystemClock.elapsedRealtime()-start
            val restoreStart=SystemClock.elapsedRealtime()
            val enabled=shell("pm enable --user current $pkg/$alpha")
            val restored=scanExpected(listOf(alpha,beta))
            assertTrue("Primary restore: $enabled",catalog.launchable(restored.apps.getValue(id).first(),id))
            assertTrue(id in com.dpsmpx.dplauncher.core.ProfileScanPolicy.changedKeys(after.apps,restored.apps,::primaryCatalogIconSame))
            assertEquals(before.apps.getValue(id).map{it.componentName},restored.apps.getValue(id).map{it.componentName})
            assertFalse(id in com.dpsmpx.dplauncher.core.ProfileScanPolicy.changedKeys(before.apps,restored.apps,::primaryCatalogIconSame))
            android.util.Log.i("DPLauncherRealCatalog","fixture_primary_delta=passed disable_ms=$disableMs "+
                "restore_ms=${SystemClock.elapsedRealtime()-restoreStart} aliases=2")
        }finally{
            shell("pm enable --user current $pkg/$alpha")
        }
    }
}
