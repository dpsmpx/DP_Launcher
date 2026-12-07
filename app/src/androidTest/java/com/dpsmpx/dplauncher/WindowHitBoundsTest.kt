// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.graphics.RectF
import android.view.View
import android.widget.FrameLayout
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WindowHitBoundsTest{
    @Test fun nestedLayoutAndClippingWithoutScreenLocation(){
        val inst=InstrumentationRegistry.getInstrumentation()
        inst.runOnMainSync{
            val root=FrameLayout(inst.targetContext)
            val panel=FrameLayout(inst.targetContext).apply{clipChildren=true;clipToPadding=true;setPadding(5,8,5,8)}
            val cell=View(inst.targetContext)
            root.addView(panel);panel.addView(cell)
            root.layout(0,0,300,400);panel.layout(20,40,220,240);cell.layout(10,12,70,60)
            assertEquals(RectF(30f,52f,90f,100f),WindowHitBounds.visible(root,cell))
            panel.scrollTo(0,30)
            assertEquals(RectF(30f,48f,90f,70f),WindowHitBounds.visible(root,cell))
            cell.translationX=15f
            assertEquals(RectF(45f,48f,105f,70f),WindowHitBounds.visible(root,cell))
            cell.visibility=View.INVISIBLE
            assertNull(WindowHitBounds.visible(root,cell))
        }
    }
}
