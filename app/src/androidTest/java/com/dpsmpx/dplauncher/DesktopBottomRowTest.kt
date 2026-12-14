// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.GridView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DesktopBottomRowTest{
    @Test fun realLastRowFitsWithAndWithoutDockAndOverflowRemainsAccessible(){
        assumeTrue(InstrumentationRegistry.getArguments().getString("dpDisposable")=="true")
        assertTrue(Build.HARDWARE in listOf("ranchu","goldfish")||Build.FINGERPRINT.startsWith("generic"))
        val inst=InstrumentationRegistry.getInstrumentation()
        val ctx=inst.targetContext
        val prefs=ctx.getSharedPreferences("ui",android.content.Context.MODE_PRIVATE)
        val keys=listOf("fixedDesktop","dockEnabled","independentLayout","cellDp","orientationMode","autoCategories")
        val old=prefs.all.filterKeys{it in keys}
        val store=WorkspaceStore(ctx)
        val original=store.load()
        var activity:HomeActivity?=null
        fun find(v:View):GridView?{
            if(v is GridView)return v
            if(v is ViewGroup)for(i in 0 until v.childCount)find(v.getChildAt(i))?.let{return it}
            return null
        }
        fun close(){
            inst.runOnMainSync{activity?.finish()}
            inst.waitForIdleSync()
            activity=null
        }
        fun launch():GridView{
            val home=inst.startActivitySync(Intent(ctx,HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as HomeActivity
            activity=home
            val deadline=SystemClock.uptimeMillis()+15000
            do{
                inst.waitForIdleSync()
                var result:GridView?=null
                inst.runOnMainSync{
                    val grid=find(home.window.decorView)
                    if(home.catalogSettledForTest()&&grid!=null&&grid.isLaidOut&&!grid.isLayoutRequested&&grid.childCount>0)
                        result=grid
                }
                result?.let{return it}
                SystemClock.sleep(50)
            }while(SystemClock.uptimeMillis()<deadline)
            error("Desktop grid not ready")
        }
        try{
            val scan=ProfileCatalog(ctx,ctx.getSystemService(LauncherApps::class.java)).scan(false)
            val catalog=scan.apps.map{(id,items)->CatalogItem(id,items.first().label.toString(),null)}
            assertTrue(catalog.isNotEmpty())
            val app=catalog.first().id
            for(dock in listOf(false,true)){
                val fixture=Workspace()
                assertTrue(fixture.reconcile(catalog,autoCategories=false))
                store.save(fixture)
                check(prefs.edit().putBoolean("fixedDesktop",false).putBoolean("dockEnabled",dock)
                    .putBoolean("independentLayout",true).putBoolean("autoCategories",false)
                    .putInt("cellDp",48).putString("orientationMode","PORTRAIT").commit())
                val empty=launch()
                var capacity=0
                inst.runOnMainSync{
                    capacity=empty.count
                    assertTrue(capacity>empty.numColumns)
                    assertFalse("Empty desktop scrolls, dock=$dock",empty.canScrollVertically(1))
                }
                close()
                assertTrue(fixture.place(app,Workspace.ROOT,capacity-1,Orientation.PORTRAIT))
                store.save(fixture)
                val full=launch()
                inst.runOnMainSync{
                    assertEquals("No extra row, dock=$dock",capacity,full.count)
                    assertFalse("Bottom shortcut must not create scroll, dock=$dock",full.canScrollVertically(1))
                    assertFalse(full.canScrollVertically(-1))
                    val child=requireNotNull(full.getChildAt(capacity-1-full.firstVisiblePosition))
                    assertEquals(capacity-1,full.getPositionForView(child))
                    assertTrue("Bottom shortcut must fit",child.bottom<=full.height-full.paddingBottom)
                    assertTrue(child.height>0)
                }
                close()
                assertEquals(capacity-1,store.load().get(app)?.portrait)
                assertTrue(fixture.place(app,Workspace.ROOT,capacity,Orientation.PORTRAIT))
                store.save(fixture)
                val overflow=launch()
                inst.runOnMainSync{
                    assertTrue("Actual overflow must remain scrollable",overflow.canScrollVertically(1))
                    assertTrue(overflow.count>capacity)
                }
                close()
                assertEquals(capacity,store.load().get(app)?.portrait)
            }
        }finally{
            close()
            store.save(original)
            check(prefs.edit().apply{
                for(key in keys){
                    remove(key)
                    when(val value=old[key]){
                        is Boolean->putBoolean(key,value)
                        is Int->putInt(key,value)
                        is String->putString(key,value)
                    }
                }
            }.commit())
        }
    }
}
