// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.ComponentName
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackupRebootProbeTest{
    @Test fun debugProbeRequiresPrivilegedCaller(){
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        @Suppress("DEPRECATION")
        val info=ctx.packageManager.getActivityInfo(ComponentName(ctx,BackupRebootProbeActivity::class.java),0)
        assertTrue(info.exported)
        assertEquals("android.permission.DUMP",info.permission)
        assertFalse(info.directBootAware)
    }
}
