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
        // UiAutomationConnection uses Runtime.exec(String), not a shell parser.
        // Component names and colon-separated lists are already single arguments.
        // Shell quotes would be stored literally and prevent Android from binding DP.
        fun read(key:String)=shell("settings --user current get secure "+key)
        fun write(key:String,value:String){
            require(value.matches(Regex("[A-Za-z0-9_.$/:+-]+"))){"Invalid settings token"}
            shell("settings --user current put secure "+key+" "+value)
            assertEquals("Secure setting write failed: "+key,value,read(key))
        }
        fun restore(key:String,value:String){
            if(value=="null"||value.isEmpty())shell("settings --user current delete secure "+key)
            else write(key,value)
        }
        val oldServices=read("enabled_accessibility_services")
        val oldEnabled=read("accessibility_enabled")
        val prefs=NavigationPrefs.prefs(context)
        val hadPreference=prefs.contains("enabled")
        val oldPreference=NavigationPrefs.enabled(context)
        val serviceComponent=ComponentName(context,NavigationGestureService::class.java)
        val component=serviceComponent.flattenToString()
        fun components(value:String)=value.split(':').filter{ComponentName.unflattenFromString(it)!=null}
        val existing=components(oldServices)
        fun listed()=components(read("enabled_accessibility_services")).any{
            ComponentName.unflattenFromString(it)==serviceComponent
        }
        fun waitFor(label:String,condition:()->Boolean){
            val deadline=SystemClock.elapsedRealtime()+20_000
            do{
                var satisfied=false
                inst.runOnMainSync{satisfied=condition()}
                if(satisfied)return
                SystemClock.sleep(100)
            }while(SystemClock.elapsedRealtime()<deadline)
            android.util.Log.e("DPNavigationTest","Enabled="+read("enabled_accessibility_services")+
                " accessibility="+read("accessibility_enabled")+" connected="+NavigationGestureService.connected+
                " active="+NavigationGestureService.active+" zones="+NavigationGestureService.attachedZoneCount)
            android.util.Log.e("DPNavigationTest",shell("dumpsys accessibility").take(12000))
            fail(label)
        }
        fun setEnabled(value:Boolean){inst.runOnMainSync{NavigationPrefs.setEnabled(context,value)}}
        try{
            setEnabled(false)
            write("enabled_accessibility_services",(existing+component).distinct().joinToString(":"))
            // Android may already set this itself when enabling a component.
            if(read("accessibility_enabled")!="1")write("accessibility_enabled","1")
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
            val remaining=existing.filterNot{ComponentName.unflattenFromString(it)==serviceComponent}
            // API 26 does not reliably clear the active service list with settings delete.
            // A colon-only list contains zero valid components and survives Runtime.exec tokenization.
            val revoked=remaining.joinToString(":").ifEmpty{":"}
            shell("settings --user current put secure enabled_accessibility_services "+revoked)
            // AccessibilityManager can normalize the list asynchronously. Check component membership
            // and actual detach/unbind rather than requiring the literal provider representation.
            waitFor("Revocation must remove the DP component and all overlays"){
                !NavigationGestureService.connected&&!NavigationGestureService.active&&NavigationGestureService.attachedZoneCount==0
            }
            assertFalse("DP is still listed in enabled_accessibility_services: "+read("enabled_accessibility_services"),listed())
            assertEquals("Revocation must preserve unrelated accessibility services",
                remaining.mapNotNull{ComponentName.unflattenFromString(it)}.toSet(),
                components(read("enabled_accessibility_services")).mapNotNull{ComponentName.unflattenFromString(it)}.toSet())
        }finally{
            setEnabled(false)
            try{
                if(components(oldServices).isEmpty()){
                    shell("settings --user current put secure enabled_accessibility_services :")
                    // Restore absence if supported; the empty component list is already safe.
                    if(oldServices=="null"||oldServices.isEmpty())
                        shell("settings --user current delete secure enabled_accessibility_services")
                }else restore("enabled_accessibility_services",oldServices)
            }finally{
                restore("accessibility_enabled",oldEnabled)
            }
            inst.runOnMainSync{
                if(hadPreference)NavigationPrefs.setEnabled(context,oldPreference)
                else prefs.edit().remove("enabled").apply()
            }
        }
    }
}
