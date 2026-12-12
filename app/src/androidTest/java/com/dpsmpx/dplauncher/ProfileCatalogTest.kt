// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.ComponentName
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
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
        assertTrue(scan.secondaryStates.isEmpty())
        assertTrue(scan.secondaryScopes.isEmpty())
        assertSame("Personal-only scan needs no additional profile queries",scan,catalog.revalidateSecondary(scan))
        assertTrue(scan.summary.personal in listOf(ProfileScanState.READY,ProfileScanState.EMPTY))
        for((id,items) in scan.apps){
            val info=items.first()
            assertFalse(catalog.launchable(info,"app:wrong.package"))
            val app=launcher.getApplicationInfo(info.componentName.packageName,0,info.user)
            val expected=launcher.isPackageEnabled(info.componentName.packageName,info.user)&&
                launcher.isActivityEnabled(info.componentName,info.user)&&app.enabled&&
                app.flags and ApplicationInfo.FLAG_SUSPENDED==0
            assertEquals(expected,catalog.launchable(info,id))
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
    /** A real, separately installed APK with three launcher aliases. Never mutate
     * an arbitrary device package or count this one fixture as a scale matrix. */
    @Test fun installedFixturePrimaryComponentChangesAndRecovers(){
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("dpCatalogFixture")=="true")
        assertEquals("true",InstrumentationRegistry.getArguments().getString("dpDisposable"))
        assertTrue(android.os.Build.HARDWARE in listOf("ranchu","goldfish")||
            android.os.Build.FINGERPRINT.startsWith("generic"))
        assertEquals("Fixture QA requires disposable primary user 0",
            android.os.UserHandle.getUserHandleForUid(0),Process.myUserHandle())
        val inst=InstrumentationRegistry.getInstrumentation()
        val context=inst.targetContext
        val launcher=context.getSystemService(LauncherApps::class.java)
        val catalog=ProfileCatalog(context,launcher)
        val pkg="com.dpsmpx.dplauncher.qacatalog"
        val id=ProfileIdentity.PERSONAL+pkg
        val alpha="$pkg.Alpha"
        val beta="$pkg.Beta"
        val gamma="$pkg.Gamma"
        fun shell(command:String)=android.os.ParcelFileDescriptor.AutoCloseInputStream(
            inst.uiAutomation.executeShellCommand(command)).bufferedReader().use{it.readText().trim()}
        val pm=context.packageManager
        val primary=ComponentName(pkg,alpha)
        fun request(action:String,state:Int)=shell("am broadcast --user 0 -a $pkg.$action "+
            "-n $pkg/.CatalogControlReceiver -f 0x20 --ei state $state")
        fun transition(action:String,expectedState:Int){
            // Explicit ordered broadcast to the separately installed fixture.
            // Its own UID performs the state change, on API26 as well as API35.
            // Include freshly installed (stopped) packages without launching an activity.
            val output=request("SET_ALPHA_STATE",expectedState)
            val state=pm.getComponentEnabledSetting(primary)
            android.util.Log.i("DPLauncherRealCatalog","fixture_alias_action=$action state=$state shell_output=$output")
            assertEquals("Fixture $action did not change $primary; stdout=$output",expectedState,state)
            assertTrue("Fixture $action failed to acknowledge: $output",
                output.contains("result=-1")&&output.contains("state=$expectedState"))
        }
        fun scanExpected(expected:List<String>):ProfileCatalog.Scan{
            val deadline=SystemClock.elapsedRealtime()+15000L
            var last:List<String>
            do{
                val scan=catalog.scan(false)
                last=scan.apps[id].orEmpty().map{it.componentName.className}
                if(last==expected&&scan.summary.personal==ProfileScanState.READY&&
                    ProfileIdentity.PERSONAL in scan.authoritativeScopes){
                    val direct=launcher.getActivityList(pkg,Process.myUserHandle())
                        .map{it.componentName.className}.sorted()
                    if(direct==expected)return scan
                }
                SystemClock.sleep(100)
            }while(SystemClock.elapsedRealtime()<deadline)
            val direct=launcher.getActivityList(pkg,Process.myUserHandle()).map{it.componentName.className}.sorted()
            throw AssertionError("Fixture expected $expected, observed $last; "+
                "direct LauncherApps=$direct; primary state=${pm.getComponentEnabledSetting(primary)}")
        }
        val before=scanExpected(listOf(alpha,beta,gamma))
        val oldPrimary=before.apps.getValue(id).first()
        assertTrue("Fixture must be marked testOnly for controlled component changes",
            (oldPrimary.applicationInfo.flags and ApplicationInfo.FLAG_TEST_ONLY)!=0)
        assertTrue(catalog.launchable(oldPrimary,id))
        val initialState=pm.getComponentEnabledSetting(primary)
        assertEquals("Fresh fixture must start with its manifest state",
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,initialState)
        var failure:Throwable?=null
        try{
            // A request for an unsupported state or action must not change the alias.
            val invalidState=request("SET_ALPHA_STATE",PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
            assertTrue("Unexpected state was not rejected: $invalidState",
                invalidState.contains("result=0")&&invalidState.contains("invalid fixture state"))
            assertEquals(initialState,pm.getComponentEnabledSetting(primary))
            val invalidAction=request("INVALID_ACTION",PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
            assertTrue("Unexpected action was not rejected: $invalidAction",
                invalidAction.contains("result=0")&&invalidAction.contains("fixture guard rejected"))
            assertEquals(initialState,pm.getComponentEnabledSetting(primary))
            val start=SystemClock.elapsedRealtime()
            transition("disable",PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
            val after=scanExpected(listOf(beta,gamma))
            assertFalse("Disabled primary must not be launchable",catalog.launchable(oldPrimary,id))
            assertTrue(catalog.launchable(after.apps.getValue(id).first(),id))
            val changes=com.dpsmpx.dplauncher.core.ProfileScanPolicy.changedKeys(before.apps,after.apps,::primaryCatalogIconSame)
            assertTrue("An unchanged package ID must still invalidate its primary icon",id in changes)
            assertTrue(id in before.apps&&id in after.apps)
            val disableMs=SystemClock.elapsedRealtime()-start
            val restoreStart=SystemClock.elapsedRealtime()
            transition("default-state",initialState)
            val restored=scanExpected(listOf(alpha,beta,gamma))
            assertTrue("Restored primary must be launchable",catalog.launchable(restored.apps.getValue(id).first(),id))
            assertTrue(id in com.dpsmpx.dplauncher.core.ProfileScanPolicy.changedKeys(after.apps,restored.apps,::primaryCatalogIconSame))
            assertEquals(before.apps.getValue(id).map{it.componentName},restored.apps.getValue(id).map{it.componentName})
            assertFalse(id in com.dpsmpx.dplauncher.core.ProfileScanPolicy.changedKeys(before.apps,restored.apps,::primaryCatalogIconSame))
            android.util.Log.i("DPLauncherRealCatalog","fixture_primary_delta=passed disable_ms=$disableMs "+
                "restore_ms=${SystemClock.elapsedRealtime()-restoreStart} aliases=3")
        }catch(error:Throwable){
            failure=error
            throw error
        }finally{
            // Preserve the original assertion if recovery also fails; the outer
            // disposable runner uninstalls this package even after a test failure.
            try{
                if(pm.getComponentEnabledSetting(primary)!=initialState)
                    transition("default-state",initialState)
            }catch(cleanup:Throwable){
                val original=failure
                if(original!=null)original.addSuppressed(cleanup) else throw cleanup
            }
        }
    }
}
