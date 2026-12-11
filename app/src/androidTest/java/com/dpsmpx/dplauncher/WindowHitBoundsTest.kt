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
    @Test fun reusableBoundsMatchReferenceAcrossDeepScrollAndClipping(){
        val inst=InstrumentationRegistry.getInstrumentation()
        inst.runOnMainSync{
            val root=FrameLayout(inst.targetContext)
            val a=FrameLayout(inst.targetContext)
            val b=FrameLayout(inst.targetContext)
            val c=FrameLayout(inst.targetContext)
            val cell=View(inst.targetContext)
            root.addView(a);a.addView(b);b.addView(c);c.addView(cell)
            root.layout(0,0,320,480);a.layout(30,40,290,430)
            b.layout(-10,10,250,350);c.layout(10,-20,230,260);cell.layout(-5,12,105,112)
            a.setPadding(3,5,7,9);b.setPadding(2,4,6,8);c.setPadding(5,6,7,8)
            val scratch=RectF()
            fun reference(view:View):RectF?{
                if(view.width<=0||view.height<=0||view.visibility!=View.VISIBLE)return null
                val (x,y)=WindowHitBounds.origin(root,view) ?: return null
                val rect=RectF(x,y,x+view.width,y+view.height)
                var node=view
                while(node!==root){
                    val parent=node.parent as? android.view.ViewGroup ?: return null
                    if(parent.visibility!=View.VISIBLE)return null
                    val (px,py)=WindowHitBounds.origin(root,parent) ?: return null
                    if(parent.clipChildren||parent.clipToPadding||parent===root){
                        val l=if(parent.clipToPadding)parent.paddingLeft else 0
                        val t=if(parent.clipToPadding)parent.paddingTop else 0
                        val r=if(parent.clipToPadding)parent.paddingRight else 0
                        val b=if(parent.clipToPadding)parent.paddingBottom else 0
                        if(!rect.intersect(px+l,py+t,px+parent.width-r,py+parent.height-b))return null
                    }
                    node=parent
                }
                return rect.takeIf{it.intersect(0f,0f,root.width.toFloat(),root.height.toFloat())&&!it.isEmpty}
            }
            for(clip in listOf(false,true))for(padding in listOf(false,true))for(scroll in listOf(-20,0,17,200)){
                a.clipChildren=clip;b.clipChildren=!clip;c.clipChildren=clip
                a.clipToPadding=padding;b.clipToPadding=!padding;c.clipToPadding=padding
                a.scrollTo(scroll,scroll);b.scrollTo(-scroll/2,scroll/2);c.scrollTo(0,scroll)
                cell.translationX=12.5f;b.translationY=-4.5f
                for(view in listOf(root,a,b,c,cell)){
                    val expected=reference(view)
                    assertEquals(expected,WindowHitBounds.visible(root,view))
                    assertEquals(expected!=null,WindowHitBounds.visibleInto(root,view,scratch))
                    if(expected!=null){
                        assertEquals(expected,scratch)
                        assertTrue(WindowHitBounds.contains(root,view,expected.centerX(),expected.centerY(),scratch))
                        assertFalse(WindowHitBounds.contains(root,view,expected.right,expected.centerY(),scratch))
                        assertFalse(WindowHitBounds.contains(root,view,expected.centerX(),expected.bottom,scratch))
                    }
                }
            }
            b.visibility=View.INVISIBLE
            assertFalse(WindowHitBounds.visibleInto(root,cell,scratch))
            b.visibility=View.VISIBLE;c.removeView(cell)
            assertFalse(WindowHitBounds.contains(root,cell,40f,40f,scratch))
        }
    }
    @Test fun scratchIsSafeAfterRejectedAndZeroSizedViews(){
        val inst=InstrumentationRegistry.getInstrumentation()
        inst.runOnMainSync{
            val root=FrameLayout(inst.targetContext)
            val cell=View(inst.targetContext)
            root.addView(cell);root.layout(0,0,100,100);cell.layout(10,10,50,50)
            val scratch=RectF()
            assertTrue(WindowHitBounds.contains(root,cell,20f,20f,scratch))
            cell.layout(10,10,10,50)
            assertFalse(WindowHitBounds.contains(root,cell,20f,20f,scratch))
            cell.layout(10,10,50,50)
            assertTrue(WindowHitBounds.contains(root,cell,10f,10f,scratch))
            assertFalse(WindowHitBounds.contains(root,cell,50f,50f,scratch))
            cell.translationY=150f
            assertFalse(WindowHitBounds.contains(root,cell,20f,20f,scratch))
        }
    }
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
