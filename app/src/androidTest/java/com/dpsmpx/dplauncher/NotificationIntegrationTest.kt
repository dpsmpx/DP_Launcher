// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.Manifest
import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotificationIntegrationTest{
    @Test fun disposableRealNotificationsRespectIndependentConsentAndRevocation(){
        val args=InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("dpDisposable")=="true"&&args.getString("dpCatalogFixture")=="true")
        assertTrue("Refusing notification changes on physical hardware",
            Build.HARDWARE in listOf("ranchu","goldfish")||Build.FINGERPRINT.startsWith("generic"))
        val inst=InstrumentationRegistry.getInstrumentation()
        val context=inst.targetContext
        val fixture="com.dpsmpx.dplauncher.qacatalog"
        val id="app:$fixture"
        val listener=ComponentName(context,LauncherNotificationListener::class.java)
        val component=listener.flattenToString()
        val prefs=DpWallpaperSettings.prefs(context)
        val oldBadge=prefs.all["badgeMode"]
        val oldWallpaper=prefs.all[WallpaperNotificationData.KEY]
        val automation=inst.uiAutomation
        fun shell(command:String)=ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command))
            .bufferedReader().use{it.readText().trim()}
        // Android 8.0 does not grant listener access through the modern shell
        // command on our QA image. Preserve the legacy secure setting exactly
        // (apart from equivalent absent/empty state), never overwrite other grants.
        val legacy=Build.VERSION.SDK_INT==26
        val setting="enabled_notification_listeners"
        val initialListeners=if(legacy)shell("settings --user current get secure $setting") else ""
        val previous=if(initialListeners=="null"||initialListeners.isEmpty())emptyList()
            else initialListeners.split(':').filter{it.isNotEmpty()}
        if(legacy)assertTrue(previous.all{ComponentName.unflattenFromString(it)!=null&&it.matches(Regex("[A-Za-z0-9_.$/+-]+"))})
        fun setLegacy(value:String){
            if(value.isEmpty()||value=="null")shell("settings --user current delete secure $setting")
            else shell("settings --user current put secure $setting $value")
        }
        fun grant(){
            if(legacy)setLegacy((previous+component).joinToString(":"))
            else shell("cmd notification allow_listener $component")
        }
        fun revoke(){
            if(legacy)setLegacy(initialListeners)
            else shell("cmd notification disallow_listener $component")
        }
        fun waitFor(message:String,predicate:()->Boolean){
            val deadline=SystemClock.elapsedRealtime()+15000L
            do{
                if(predicate())return
                SystemClock.sleep(100)
            }while(SystemClock.elapsedRealtime()<deadline)
            fail(message)
        }
        fun setOptions(mode:String,wallpaper:Boolean){
            inst.runOnMainSync{
                prefs.edit().putString("badgeMode",mode).putBoolean(WallpaperNotificationData.KEY,wallpaper).apply()
                NotificationBadges.refresh()
            }
        }
        fun fixtureAction(action:String){
            val result=shell("am broadcast --include-stopped-packages -n $fixture/.CatalogControlReceiver -a $fixture.$action")
            assertTrue("Fixture broadcast failed: $action",result.contains("result=-1"))
        }
        fun publicTitle()=WallpaperNotificationData.snapshot?.lines?.any{it.contains("DP QA public title")}==true
        fun noExcludedTitles()=WallpaperNotificationData.snapshot?.lines?.none{
            it.contains("DP QA secret title")||it.contains("DP QA summary title")
        }==true
        // This isolated test owns the grant; never revoke a pre-existing listener.
        assertFalse("Unexpected existing notification listener grant",NotificationBadges.allowed(context))
        val fixtureGranted=Build.VERSION.SDK_INT>=33&&context.packageManager.checkPermission(
            Manifest.permission.POST_NOTIFICATIONS,fixture)==PackageManager.PERMISSION_GRANTED
        try{
            if(Build.VERSION.SDK_INT>=33&&!fixtureGranted){
                shell("pm grant $fixture android.permission.POST_NOTIFICATIONS")
                assertEquals(PackageManager.PERMISSION_GRANTED,context.packageManager.checkPermission(
                    Manifest.permission.POST_NOTIFICATIONS,fixture))
            }
            fixtureAction("CLEAR_QA_NOTIFICATIONS")
            setOptions("COUNT",false)
            grant()
            waitFor("Notification listener access not granted"){NotificationBadges.allowed(context)}
            fixtureAction("POST_QA_NOTIFICATIONS")
            waitFor("Real notifications did not reach badge projection"){
                NotificationBadges.count(id)==2&&WallpaperNotificationData.snapshot==null
            }
            setOptions("OFF",true)
            waitFor("Wallpaper-only projection missing"){
                NotificationBadges.count(id)==0&&publicTitle()&&noExcludedTitles()
            }
            setOptions("DOT",true)
            waitFor("Independent opt-ins did not combine"){
                NotificationBadges.count(id)==2&&publicTitle()&&noExcludedTitles()
            }
            setOptions("invalid",true)
            waitFor("Malformed badge mode enabled badge projection"){
                NotificationBadges.count(id)==0&&publicTitle()&&noExcludedTitles()
            }
            setOptions("COUNT",true)
            waitFor("Both projections did not recover"){
                NotificationBadges.count(id)==2&&publicTitle()&&noExcludedTitles()
            }
            fixtureAction("CLEAR_QA_NOTIFICATIONS")
            waitFor("Removal did not refresh projections"){
                NotificationBadges.count(id)==0&&WallpaperNotificationData.snapshot?.lines?.none{
                    it.contains("DP QA public title")
                }==true
            }
            fixtureAction("POST_QA_NOTIFICATIONS")
            waitFor("Fixture re-post not observed"){NotificationBadges.count(id)==2&&publicTitle()}
            revoke()
            waitFor("Notification access not revoked"){!NotificationBadges.allowed(context)}
            inst.runOnMainSync{NotificationBadges.refresh()}
            waitFor("Revocation retained private data"){
                NotificationBadges.count(id)==0&&WallpaperNotificationData.snapshot==null
            }
        }finally{
            try{revoke()}
            finally{
                try{fixtureAction("CLEAR_QA_NOTIFICATIONS")}
                finally{
                    if(Build.VERSION.SDK_INT>=33&&!fixtureGranted)
                        shell("pm revoke $fixture android.permission.POST_NOTIFICATIONS")
                    inst.runOnMainSync{
                        prefs.edit().apply{
                            if(oldBadge is String)putString("badgeMode",oldBadge) else remove("badgeMode")
                            if(oldWallpaper is Boolean)putBoolean(WallpaperNotificationData.KEY,oldWallpaper) else remove(WallpaperNotificationData.KEY)
                        }.apply()
                        NotificationBadges.refresh()
                    }
                }
            }
        }
        assertFalse(NotificationBadges.allowed(context))
        assertEquals(0,NotificationBadges.count(id))
        assertNull(WallpaperNotificationData.snapshot)
        android.util.Log.i("DPNotificationQA","DP_NOTIFICATION_FIXTURE_PASS")
    }
}
