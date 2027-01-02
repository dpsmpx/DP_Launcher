package com.dpsmpx.dplauncher
import android.content.Intent
import android.content.Context
import android.widget.Button
import android.view.View
import android.view.ViewGroup
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SetupActivityTest {
    @Test fun finishWithoutRequestingPermissions(){
        val inst=InstrumentationRegistry.getInstrumentation()
        val ctx=inst.targetContext
        val setup=ctx.getSharedPreferences("setup",Context.MODE_PRIVATE)
        val previous=setup.getBoolean("completed",false)
        val had=setup.contains("completed")
        val before=ctx.checkSelfPermission(android.Manifest.permission.READ_CONTACTS)
        val activity=inst.startActivitySync(Intent(ctx,SetupActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        fun find(v:View):Button?{
            if(v is Button&&v.text.toString()==activity.getString(R.string.setup_skip))return v
            if(v is ViewGroup)for(i in 0 until v.childCount)find(v.getChildAt(i))?.let{return it}
            return null
        }
        try{
            inst.runOnMainSync{
                recordMaterialExample(requireNotNull(activity.findViewById<View>(android.R.id.content)),"setup")
                assertTrue(requireNotNull(find(activity.window.decorView)).performClick())
            }
            inst.waitForIdleSync()
            assertTrue(SetupActivity.completed(ctx))
            assertEquals(before,ctx.checkSelfPermission(android.Manifest.permission.READ_CONTACTS))
        }finally{
            inst.runOnMainSync{activity.finish()}
            setup.edit().apply{if(had)putBoolean("completed",previous)else remove("completed")}.commit()
        }
    }
}
