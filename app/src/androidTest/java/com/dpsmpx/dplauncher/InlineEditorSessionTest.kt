// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class InlineEditorSessionTest{
    @Test fun openAndCloseRestoreOriginalRootAndScroll(){
        val inst=InstrumentationRegistry.getInstrumentation()
        inst.runOnMainSync{
            val ctx=inst.targetContext
            val surface=FrameLayout(ctx)
            val root=FrameLayout(ctx).apply{
                importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_YES
                descendantFocusability=ViewGroup.FOCUS_AFTER_DESCENDANTS
            }
            val scroll=FrameLayout(ctx)
            surface.addView(root);root.addView(scroll)
            scroll.scrollTo(0,83)
            val layer=FrameLayout(ctx)
            val editor=View(ctx).apply{isFocusableInTouchMode=true}
            layer.addView(editor)
            val session=InlineEditorSession()
            assertFalse(session.active)
            assertTrue(session.open(root,surface,layer,editor,scroll,42))
            assertTrue(session.active);assertTrue(session.isCurrent(layer))
            assertSame(surface,layer.parent)
            assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS,root.importantForAccessibility)
            assertEquals(ViewGroup.FOCUS_BLOCK_DESCENDANTS,root.descendantFocusability)
            session.close(root,scroll)
            assertFalse(session.active);assertFalse(session.isCurrent(layer));assertNull(layer.parent)
            assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_YES,root.importantForAccessibility)
            assertEquals(ViewGroup.FOCUS_AFTER_DESCENDANTS,root.descendantFocusability)
            assertEquals(42,scroll.scrollY)
            scroll.scrollTo(0,99)
            session.close(root,scroll)
            assertEquals(99,scroll.scrollY)
        }
    }
    @Test fun committingKeepsCurrentScrollAndOldCallbacksAreRejected(){
        val inst=InstrumentationRegistry.getInstrumentation()
        inst.runOnMainSync{
            val ctx=inst.targetContext
            val surface=FrameLayout(ctx);val root=FrameLayout(ctx)
            val scroll=FrameLayout(ctx);surface.addView(root);root.addView(scroll)
            val session=InlineEditorSession()
            val first=FrameLayout(ctx);val a=View(ctx);first.addView(a)
            val second=FrameLayout(ctx);val b=View(ctx);second.addView(b)
            assertTrue(session.open(root,surface,first,a,scroll,10))
            assertFalse(session.open(root,surface,second,b,scroll,20))
            assertTrue(session.isCurrent(first));assertNull(second.parent)
            scroll.scrollTo(0,70)
            session.close(root,scroll,restoreScroll=false)
            assertEquals(70,scroll.scrollY)
            assertTrue(session.open(root,surface,second,b,scroll,70))
            assertFalse(session.isCurrent(first));assertTrue(session.isCurrent(second))
            surface.removeView(second)
            assertFalse(session.isCurrent(second))
            session.close(root,scroll)
            assertFalse(session.active)
        }
    }
    @Test fun replacementRootAndScrollAreNotOverwritten(){
        val inst=InstrumentationRegistry.getInstrumentation()
        inst.runOnMainSync{
            val ctx=inst.targetContext
            val surface=FrameLayout(ctx);val root=FrameLayout(ctx)
            root.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
            root.descendantFocusability=ViewGroup.FOCUS_BEFORE_DESCENDANTS
            val oldScroll=FrameLayout(ctx);root.addView(oldScroll);surface.addView(root)
            val layer=FrameLayout(ctx);val editor=View(ctx);layer.addView(editor)
            val session=InlineEditorSession()
            assertTrue(session.open(root,surface,layer,editor,oldScroll,10))
            oldScroll.scrollTo(0,90)
            val replacement=FrameLayout(ctx).apply{
                importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
                descendantFocusability=ViewGroup.FOCUS_AFTER_DESCENDANTS
            }
            val newScroll=FrameLayout(ctx);replacement.addView(newScroll)
            newScroll.scrollTo(0,55)
            surface.removeView(root);surface.addView(replacement)
            session.close(replacement,newScroll)
            assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO,replacement.importantForAccessibility)
            assertEquals(ViewGroup.FOCUS_AFTER_DESCENDANTS,replacement.descendantFocusability)
            assertEquals(55,newScroll.scrollY);assertEquals(90,oldScroll.scrollY)
            assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO,root.importantForAccessibility)
            assertEquals(ViewGroup.FOCUS_BEFORE_DESCENDANTS,root.descendantFocusability)
        }
    }
    @Test fun malformedOrAlreadyAttachedLayerDoesNotAlterRoot(){
        val inst=InstrumentationRegistry.getInstrumentation()
        inst.runOnMainSync{
            val ctx=inst.targetContext
            val surface=FrameLayout(ctx);val root=FrameLayout(ctx)
            surface.addView(root)
            val layer=FrameLayout(ctx);val editor=View(ctx)
            val session=InlineEditorSession()
            val accessibility=root.importantForAccessibility
            val focusability=root.descendantFocusability
            assertFalse(session.open(root,surface,layer,editor,null,null))
            layer.addView(editor);surface.addView(layer)
            assertFalse(session.open(root,surface,layer,editor,null,null))
            assertFalse(session.active)
            assertEquals(accessibility,root.importantForAccessibility)
            assertEquals(focusability,root.descendantFocusability)
        }
    }
}
