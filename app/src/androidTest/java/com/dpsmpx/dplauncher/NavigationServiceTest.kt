// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.pm.PackageManager
import android.view.accessibility.AccessibilityManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NavigationServiceTest{
    @Test fun installedServiceIsPermissionProtectedAndDoesNotRequestContent(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val component=ComponentName(context,NavigationGestureService::class.java)
        @Suppress("DEPRECATION")
        val info=context.packageManager.getServiceInfo(component,PackageManager.GET_META_DATA)
        assertEquals(Manifest.permission.BIND_ACCESSIBILITY_SERVICE,info.permission)
        assertTrue(info.exported)
        val manager=context.getSystemService(AccessibilityManager::class.java)
        val installed=manager.installedAccessibilityServiceList.single{service->
            val declaration=service.resolveInfo.serviceInfo
            declaration.packageName==component.packageName&&declaration.name==component.className
        }
        assertEquals(0,installed.eventTypes)
        assertEquals(0,installed.capabilities and AccessibilityServiceInfo.CAPABILITY_CAN_RETRIEVE_WINDOW_CONTENT)
        assertEquals(0,installed.capabilities and AccessibilityServiceInfo.CAPABILITY_CAN_PERFORM_GESTURES)
        assertEquals(0,installed.flags and AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS)
        assertEquals(0,installed.flags and AccessibilityServiceInfo.FLAG_REQUEST_TOUCH_EXPLORATION_MODE)
        assertEquals(0,installed.flags and AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS)
    }
}
