// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.graphics.RectF
import android.graphics.PointF
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.GridMetrics
import com.dpsmpx.dplauncher.core.WidgetGridCell
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class InlineEditorChromeTest{
    @Test fun liveProjectionReusesOnlyUnchangedGeometry(){
        val inst=InstrumentationRegistry.getInstrumentation()
        inst.runOnMainSync{
            val decor=FrameLayout(inst.targetContext)
            val surface=FrameLayout(inst.targetContext)
            val viewport=FrameLayout(inst.targetContext)
            val content=FrameLayout(inst.targetContext)
            val host=View(inst.targetContext)
            decor.addView(surface);surface.addView(viewport);viewport.addView(content);content.addView(host)
            decor.layout(0,0,500,500);surface.layout(10,20,410,420)
            viewport.layout(5,15,305,215);content.layout(0,0,300,400);host.layout(0,0,100,50)
            val live=InlineEditorGeometry(decor,surface,host,content,viewport,GridMetrics(6,8,50,0))
            val first=live.current()!!
            assertEquals(5f,first.left,0f);assertEquals(15f,first.top,0f)
            assertEquals(RectF(5f,15f,305f,215f),first.viewport)
            assertSame(first,live.current())
            viewport.scrollTo(0,25)
            val scrolled=live.current()!!
            assertEquals(-10f,scrolled.top,0f)
            assertEquals(first.viewport,scrolled.viewport)
            assertEquals(15f,first.top,0f)
            assertNotSame(first,scrolled);assertSame(scrolled,live.current())
            viewport.translationX=12f
            val translated=live.current()!!
            assertEquals(17f,translated.left,0f)
            assertEquals(RectF(17f,15f,317f,215f),translated.viewport)
            assertEquals(RectF(5f,15f,305f,215f),first.viewport)
            viewport.visibility=View.INVISIBLE
            assertNull(live.current())
            viewport.visibility=View.VISIBLE
            assertNotSame(translated,live.current())
            content.removeView(host)
            assertNull(live.current())
        }
    }
    @Test fun reusableOriginMatchesPairAndClearsRejectedResult(){
        val inst=InstrumentationRegistry.getInstrumentation()
        inst.runOnMainSync{
            val root=FrameLayout(inst.targetContext)
            val middle=FrameLayout(inst.targetContext)
            val child=View(inst.targetContext)
            root.addView(middle);middle.addView(child)
            root.layout(0,0,300,400);middle.layout(20,40,220,240);child.layout(10,12,70,60)
            middle.scrollTo(5,30);child.translationX=2.5f
            val out=PointF()
            assertTrue(WindowHitBounds.originInto(root,child,out))
            assertEquals(WindowHitBounds.origin(root,child),out.x to out.y)
            assertEquals(27.5f,out.x,0f);assertEquals(22f,out.y,0f)
            middle.removeView(child)
            assertFalse(WindowHitBounds.originInto(root,child,out))
            assertEquals(0f,out.x,0f);assertEquals(0f,out.y,0f)
            assertTrue(WindowHitBounds.originInto(root,root,out))
        }
    }
    @Test fun widgetAndFolderToolbarShareValidationAndKeepDistinctActions(){
        val inst=InstrumentationRegistry.getInstrumentation()
        inst.runOnMainSync{
            val ctx=inst.targetContext
            val root=FrameLayout(ctx)
            val host=View(ctx)
            root.addView(host)
            root.layout(0,0,300,400);root.setPadding(0,7,0,9)
            host.layout(20,250,120,350)
            val metrics=GridMetrics(6,8,50,0)
            val cell=WidgetGridCell(1,13,2,2)
            for((hint,label) in listOf(R.string.widget_inline_hint to R.string.widget_remove,
                R.string.folder_panel_editor_hint to R.string.folder_panel_collapse)){
                val chrome=InlineEditorChrome(ctx,metrics,hint,label)
                val editor=WidgetInlineEditorView(ctx,cell,true,true,
                    {WidgetInlineGeometry(0f,0f,300f,RectF(0f,0f,300f,400f),metrics)}, {}){false}
                var cancelled=0;var secondary=0;var applied=0
                chrome.populate(editor,root,root,host,root,{cancelled++},{secondary++})
                chrome.applyButton.setOnClickListener{applied++}
                assertSame(editor,chrome.layer.getChildAt(0))
                val bar=chrome.layer.getChildAt(1) as LinearLayout
                assertEquals(4,bar.childCount)
                val params=bar.layoutParams as FrameLayout.LayoutParams
                assertEquals(Gravity.TOP,params.gravity);assertEquals(7,params.topMargin);assertEquals(9,params.bottomMargin)
                assertEquals(ctx.getString(hint)+" "+ctx.getString(R.string.widget_keyboard_hint),editor.contentDescription)
                assertEquals(ctx.getString(label),(bar.getChildAt(2) as Button).text.toString())
                assertEquals(ctx.getString(R.string.widget_no_space),(bar.getChildAt(1) as TextView).text.toString())
                assertFalse(chrome.applyButton.isEnabled)
                chrome.describe(cell,true)
                assertTrue(chrome.applyButton.isEnabled)
                assertEquals(ctx.getString(R.string.widget_grid_coordinates,3,2,2,2),(bar.getChildAt(1) as TextView).text.toString())
                assertTrue(bar.getChildAt(0).performClick());assertTrue(bar.getChildAt(2).performClick())
                assertTrue(chrome.applyButton.performClick())
                assertEquals(1,cancelled);assertEquals(1,secondary);assertEquals(1,applied)
            }
        }
    }
    @Test fun topOrHiddenHostKeepsToolbarAtBottom(){
        val inst=InstrumentationRegistry.getInstrumentation()
        inst.runOnMainSync{
            val ctx=inst.targetContext;val root=FrameLayout(ctx);val host=View(ctx)
            root.addView(host);root.layout(0,0,300,400);host.layout(10,20,100,80)
            val m=GridMetrics(6,8,50,0)
            for(visibility in listOf(View.VISIBLE,View.INVISIBLE)){
                host.visibility=visibility
                val chrome=InlineEditorChrome(ctx,m,R.string.widget_inline_hint,R.string.widget_remove)
                val editor=WidgetInlineEditorView(ctx,WidgetGridCell(1,0,1,1),true,true,{null},{}){true}
                chrome.populate(editor,root,root,host,root,{},{})
                assertEquals(Gravity.BOTTOM,(chrome.layer.getChildAt(1).layoutParams as FrameLayout.LayoutParams).gravity)
            }
        }
    }
}
