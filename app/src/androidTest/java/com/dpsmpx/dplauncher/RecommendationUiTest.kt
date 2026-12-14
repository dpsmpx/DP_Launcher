// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.UiAutomation
import android.content.Context
import android.content.pm.LauncherApps
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.Switch
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Real settings and multi-choice dialog, with isolated local usage evidence.
 * No app launches, permissions, or real-device data are modified. */
@RunWith(AndroidJUnit4::class)
class RecommendationUiTest{
    @Test fun recommendationSelectionCancelStalenessLockAndAtomicArchive(){
        assumeTrue(InstrumentationRegistry.getArguments().getString("dpDisposable")=="true")
        assertTrue(Build.HARDWARE in listOf("ranchu","goldfish")||Build.FINGERPRINT.startsWith("generic"))
        val inst=InstrumentationRegistry.getInstrumentation()
        val ctx=inst.targetContext
        val prefs=ctx.getSharedPreferences("ui",Context.MODE_PRIVATE)
        val keys=listOf("recommendUnused","unusedDays","systemUsage","observed","launchStats","autoCategories","fixedDesktop","otherProfiles")
        val old=prefs.all.filterKeys{it in keys}
        val store=WorkspaceStore(ctx)
        val original=store.load()
        val automation=inst.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
        val serviceInfo=automation.serviceInfo
        val originalFlags=serviceInfo.flags
        serviceInfo.flags=originalFlags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
        automation.serviceInfo=serviceInfo
        fun await(description:String,condition:()->Boolean){
            val deadline=SystemClock.uptimeMillis()+10000
            do{
                inst.waitForIdleSync()
                if(condition())return
                SystemClock.sleep(80)
            }while(SystemClock.uptimeMillis()<deadline)
            fail(description)
        }
        fun node(text:String,check:(AccessibilityNodeInfo)->Boolean):Boolean{
            val root=automation.rootInActiveWindow ?: return false
            try{
                if(root.packageName?.toString()!=ctx.packageName)return false
                val matches=root.findAccessibilityNodeInfosByText(text)
                try{return matches.any{it.text?.toString()==text&&it.isVisibleToUser&&check(it)}}
                finally{matches.forEach{it.recycle()}}
            }finally{root.recycle()}
        }
        fun clickDialog(text:String){
            await("Dialog control not clickable: $text"){
                node(text){n->
                    if(n.isEnabled&&n.isClickable)n.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    else if(n.isEnabled){
                        val parent=n.parent
                        try{parent?.isClickable==true&&parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)}
                        finally{parent?.recycle()}
                    }else false
                }
            }
        }
        // Framework AlertDialog buttons may expose transformed (all-caps)
        // text to accessibility. Use their stable Android resource IDs,
        // including when disabled, rather than matching localized labels.
        fun dialogButton(id:String,check:(AccessibilityNodeInfo)->Boolean):Boolean{
            val root=automation.rootInActiveWindow ?: return false
            try{
                if(root.packageName?.toString()!=ctx.packageName)return false
                val matches=root.findAccessibilityNodeInfosByViewId("android:id/$id")
                try{return matches.any{it.isVisibleToUser&&check(it)}}
                finally{matches.forEach{it.recycle()}}
            }finally{root.recycle()}
        }
        fun pressDialogButton(id:String){
            await("Dialog button not clickable: $id"){
                dialogButton(id){it.isEnabled&&it.isClickable&&it.performAction(AccessibilityNodeInfo.ACTION_CLICK)}
            }
        }
        fun find(view:View,text:String):View?{
            if(view is android.widget.TextView&&view.text.toString()==text&&(view is Button||view is Switch))return view
            if(view is ViewGroup)for(i in 0 until view.childCount)find(view.getChildAt(i),text)?.let{return it}
            return null
        }
        try{
            val scan=ProfileCatalog(ctx,ctx.getSystemService(LauncherApps::class.java)).scan(false)
            val catalog=scan.apps.map{(id,items)->CatalogItem(id,items.first().label.toString(),null)}
            val reserved=setOf(ctx.getString(R.string.archive),ctx.getString(android.R.string.cancel),
                ctx.getString(R.string.unused_recommendations),ctx.getString(android.R.string.ok))
            val selected=catalog.filter{!ProfileIdentity.secondary(it.id)&&it.label.isNotBlank()&&it.label !in reserved}
                .groupBy{it.label}.values.filter{it.size==1}.map{it.single()}.take(2)
            assertEquals("Two distinct real installed app labels required",2,selected.size)
            val ids=selected.map{it.id}
            val fixture=Workspace()
            assertTrue(fixture.reconcile(catalog,autoCategories=false))
            store.save(fixture)
            val now=System.currentTimeMillis()
            val observed=JSONObject()
            catalog.forEach{observed.put(it.id,if(it.id in ids)now-60*UnusedPolicy.DAY_MS else now)}
            check(prefs.edit().putBoolean("recommendUnused",true).putInt("unusedDays",30)
                .putBoolean("systemUsage",false).putBoolean("autoCategories",false).putBoolean("fixedDesktop",false)
                .putBoolean("otherProfiles",false).putString("observed",observed.toString())
                .putString("launchStats","{}").commit())
            HomeGestureTest().exercise(true){home->
                fun press(res:Int){
                    inst.runOnMainSync{
                        val label=home.getString(res)
                        val control=requireNotNull(find(home.window.decorView,label)){"Missing settings control: $label"}
                        assertTrue("Disabled settings control: $label",control.isEnabled)
                        assertTrue("Non-clickable settings control: $label",control.isClickable)
                        android.util.Log.i("DPRecommendationQA","Press settings control: $label")
                        if(control is Switch){
                            // CompoundButton toggles before delegating to View.performClick().
                            // A checked-change listener alone can consume the state change
                            // while performClick() returns false (no OnClickListener).
                            val expected=!control.isChecked
                            control.performClick()
                            assertEquals("Switch did not change: $label",expected,control.isChecked)
                        }else{
                            assertTrue("Button click not handled: $label",control.performClick())
                        }
                    }
                    inst.waitForIdleSync()
                }
                fun open(){
                    press(R.string.unused_recommendations)
                    await("Both recommendation rows must be visible"){
                        selected.all{item->node(item.label){true}}
                    }
                }
                fun enabled(expected:Boolean){
                    await("Archive button enabled=$expected"){
                        dialogButton("button1"){it.isEnabled==expected}
                    }
                }
                fun closed(){await("Dialog must close"){home.hasWindowFocus()}}
                fun snapshot()=store.load().snapshot()
                press(R.string.settings_search)
                val before=snapshot()
                open()
                enabled(false)
                clickDialog(selected[0].label);enabled(true)
                clickDialog(selected[0].label);enabled(false)
                selected.forEach{clickDialog(it.label)}
                pressDialogButton("button2");closed()
                assertEquals("Cancel must preserve all entries",before,snapshot())
                open()
                selected.forEach{clickDialog(it.label)}
                // A fresh local launch record invalidates one of the selected
                // candidates while the real confirmation dialog is open.
                inst.runOnMainSync{LauncherUsageStore(prefs).recordLaunch(ids[1])}
                pressDialogButton("button1");closed()
                assertEquals("Stale selection must not archive even the other app",before,snapshot())
                check(prefs.edit().putString("launchStats","{}").commit())
                press(R.string.settings_back)
                press(R.string.settings_workspace)
                press(R.string.locked)
                assertTrue("Workspace lock must persist after switching on",store.load().locked)
                press(R.string.settings_back)
                press(R.string.settings_search)
                press(R.string.unused_recommendations)
                closed()
                assertEquals(before,snapshot())
                press(R.string.settings_back)
                press(R.string.settings_workspace)
                press(R.string.locked)
                assertFalse("Workspace lock must persist after switching off",store.load().locked)
                press(R.string.settings_back)
                press(R.string.settings_search)
                open()
                selected.forEach{clickDialog(it.label)}
                enabled(true)
                pressDialogButton("button1");closed()
                val saved=store.load()
                assertTrue(ids.all(saved::isArchived))
                assertEquals(before.filter{it.id !in ids},saved.snapshot().filter{it.id !in ids})
                assertEquals(before.size,saved.snapshot().size)
                press(R.string.unused_recommendations)
                await("No recommendations remain"){node(home.getString(R.string.no_recommendations)){true}}
                pressDialogButton("button1");closed()
                android.util.Log.i("DPRecommendationQA","DP_RECOMMENDATION_UI_PASS selected=2 cancel=true stale=true locked=true atomic=true empty=true")
            }
        }finally{
            serviceInfo.flags=originalFlags
            automation.serviceInfo=serviceInfo
            store.save(original)
            check(prefs.edit().apply{
                for(k in keys){
                    remove(k)
                    when(val v=old[k]){
                        is Boolean->putBoolean(k,v)
                        is Int->putInt(k,v)
                        is String->putString(k,v)
                    }
                }
            }.commit())
        }
    }
}
