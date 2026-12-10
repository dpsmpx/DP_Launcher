// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.pm.LauncherApps
import android.os.Process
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
        val reference=launcher.getActivityList(null,user)
            .filter{it.user==user&&it.componentName.packageName!=context.packageName}
            .groupBy{ProfileIdentity.PERSONAL+it.componentName.packageName}
            .mapValues{(_,items)->items.map{it.componentName.className}.sorted()}
        val catalog=ProfileCatalog(context,launcher)
        val scan=catalog.scan(false)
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
        assertTrue(scan.authoritativeScopes.all{it==ProfileIdentity.PERSONAL})
        assertFalse(scan.apps.keys.any{it==ProfileIdentity.PERSONAL+context.packageName})
        val repeated=catalog.scan(false)
        val changed=com.dpsmpx.dplauncher.core.ProfileScanPolicy.changedKeys(scan.apps,repeated.apps){a,b->
            a.firstOrNull()?.componentName==b.firstOrNull()?.componentName
        }
        // Compare with the direct result rather than assuming no system package changes.
        val expected=(scan.apps.keys+repeated.apps.keys).filter{id->
            scan.apps[id]?.firstOrNull()?.componentName!=repeated.apps[id]?.firstOrNull()?.componentName
        }.toSet()
        assertEquals(expected,changed)
    }
}
