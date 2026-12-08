// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.Manifest
import android.app.UiAutomation
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import org.junit.Assume.assumeTrue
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
    @Test fun disposableEmulatorBindsPausesResumesAndRevokesService(){
        // Only the isolated CI emulator uses shell settings; the shipped app never does.
        assumeTrue(InstrumentationRegistry.getArguments().getString("dpDisposable")=="true")
        assertTrue("Refusing to change accessibility on a physical device",
            Build.HARDWARE in listOf("ranchu","goldfish")||Build.FINGERPRINT.startsWith("generic"))
        val inst=InstrumentationRegistry.getInstrumentation()
        val context=inst.targetContext
        val automation=inst.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
        fun shell(command:String):String=ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command))
            .bufferedReader().use{it.readText().trim()}
        fun quote(value:String)="'"+value.replace("'","'\\''")+"'"
        fun restore(key:String,value:String){
            if(value=="null"||value.isEmpty())shell("settings delete secure "+key)
            else shell("settings put secure "+key+" "+quote(value))
        }
        val oldServices=shell("settings get secure enabled_accessibility_services")
        val oldEnabled=shell("settings get secure accessibility_enabled")
        val prefs=NavigationPrefs.prefs(context)
        val hadPreference=prefs.contains("enabled")
        val oldPreference=NavigationPrefs.enabled(context)
        val component=ComponentName(context,NavigationGestureService::class.java).flattenToString()
        val existing=oldServices.takeUnless{it=="null"||it.isEmpty()}?.split(':').orEmpty()
        fun waitFor(label:String,condition:()->Boolean){
            val deadline=SystemClock.elapsedRealtime()+15_000
            do{
                var satisfied=false
                inst.runOnMainSync{satisfied=condition()}
                if(satisfied)return
                SystemClock.sleep(100)
            }while(SystemClock.elapsedRealtime()<deadline)
            fail(label)
        }
        fun setEnabled(value:Boolean){inst.runOnMainSync{NavigationPrefs.setEnabled(context,value)}}
        try{
            setEnabled(false)
            shell("settings put secure enabled_accessibility_services "+quote((existing+component).distinct().joinToString(":")))
            shell("settings put secure accessibility_enabled 1")
            waitFor("Android must connect the service without active overlays"){
                NavigationGestureService.connected&&!NavigationGestureService.active&&NavigationGestureService.attachedZoneCount==0
            }
            setEnabled(true)
            waitFor("All three real overlay windows must attach"){
                NavigationGestureService.active&&NavigationGestureService.attachedZoneCount==3
            }
            setEnabled(false)
            waitFor("Pausing must detach every overlay while keeping service connected"){
                NavigationGestureService.connected&&!NavigationGestureService.active&&NavigationGestureService.attachedZoneCount==0
            }
            setEnabled(true)
            waitFor("Resuming must reattach all overlays"){NavigationGestureService.active}
            // Revoke only our service; any previous unrelated service setting is restored below.
            val remaining=existing.filterNot{ComponentName.unflattenFromString(it)==ComponentName(context,NavigationGestureService::class.java)}
            if(remaining.isEmpty())shell("settings delete secure enabled_accessibility_services")
            else shell("settings put secure enabled_accessibility_services "+quote(remaining.joinToString(":")))
            waitFor("Revocation must remove all overlays"){
                !NavigationGestureService.connected&&!NavigationGestureService.active&&NavigationGestureService.attachedZoneCount==0
            }
        }finally{
            setEnabled(false)
            restore("enabled_accessibility_services",oldServices)
            restore("accessibility_enabled",oldEnabled)
            inst.runOnMainSync{
                if(hadPreference)NavigationPrefs.setEnabled(context,oldPreference)
                else prefs.edit().remove("enabled").apply()
            }
        }
    }
}
