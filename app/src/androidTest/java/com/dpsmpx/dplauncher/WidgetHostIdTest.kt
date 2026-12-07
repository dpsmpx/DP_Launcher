// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.appwidget.AppWidgetHost
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WidgetHostIdTest{
    @Test fun realSystemHostIdsCanBeAllocatedAndDeleted(){
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        assumeTrue(InstrumentationRegistry.getArguments().getString("dpDisposable")=="true")
        val context=instrumentation.targetContext
        lateinit var host:AppWidgetHost
        instrumentation.runOnMainSync{host=AppWidgetHost(context,0x445159)}
        // Dedicated test host ID; never use the production widget host.
        try{
                val first=host.allocateAppWidgetId()
                val second=host.allocateAppWidgetId()
                assertTrue(first>0&&second>0&&first!=second)
                assertTrue(first in host.appWidgetIds)
                assertTrue(second in host.appWidgetIds)
                host.deleteAppWidgetId(first)
                assertFalse(first in host.appWidgetIds)
                assertTrue(second in host.appWidgetIds)
        }finally{host.deleteHost()}
    }
}
