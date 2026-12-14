// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PlatformPackageTest{
    @Test fun lightweightInstalledVersionMatchesSigningSnapshot(){
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val updates=ReleaseUpdates(ctx)
        val version=updates.installedVersion()
        val signed=ctx.packageManager.getPackageInfo(ctx.packageName,PlatformPackage.signingFlags())
        assertEquals(PlatformPackage.versionCode(signed),version.code)
        assertEquals(signed.versionName ?: "?",version.name)
        assertEquals(version.code,updates.installedCode())
        assertEquals(version.name,updates.version())
        assertTrue(version.code>0)
    }
    @Test fun installedAndArchiveReportSameNonemptySignerSet(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val pm=context.packageManager
        val flags=PlatformPackage.signingFlags()
        val installed=pm.getPackageInfo(context.packageName,flags)
        val archive=requireNotNull(pm.getPackageArchiveInfo(context.applicationInfo.sourceDir,flags))
        val current=PlatformPackage.signatures(installed).map{it.toCharsString()}.toSet()
        val fromArchive=PlatformPackage.signatures(archive).map{it.toCharsString()}.toSet()
        assertTrue("Installed signer must not be empty",current.isNotEmpty())
        assertEquals(current,fromArchive)
        assertEquals(context.packageName,archive.packageName)
        assertEquals(PlatformPackage.versionCode(installed),PlatformPackage.versionCode(archive))
        assertTrue(PlatformPackage.versionCode(installed)>0)
    }
}
