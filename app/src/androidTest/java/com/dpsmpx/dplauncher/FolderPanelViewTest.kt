package com.dpsmpx.dplauncher
import android.widget.TextView
import android.widget.ListView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FolderPanelViewTest {
    @Test fun panelHasOneListAndDelegatesHeaderAndChildActions(){
        val inst=InstrumentationRegistry.getInstrumentation()
        inst.runOnMainSync{
            val ctx=inst.targetContext
            val child=Entry("app:a",Kind.APP,"A","folder:a",0,0)
            var opened:String?=null;var folder=false;var edit=false;var fresh=true
            val view=FolderPanelView(ctx,"folder:a","A",listOf(child),FolderPanel(2,2),{it.label},
                {e,old->(old as? TextView ?: TextView(ctx)).apply{contentDescription=e.label}},
                {fresh},{opened=it.id},{folder=true},{edit=true},{_,_,_->})
            assertEquals(2,view.childCount)
            val header=view.getChildAt(0) as TextView
            val list=view.getChildAt(1) as ListView
            assertEquals(1,list.adapter.count)
            assertTrue(header.performClick());assertTrue(folder)
            assertTrue(header.performLongClick());assertTrue(edit)
            val row=list.adapter.getView(0,null,list)
            list.performItemClick(row,0,0);assertEquals(child.id,opened)
            val initial=view.background
            view.refreshHighlight();assertSame(initial,view.background)
            fresh=false;view.refreshHighlight();assertEquals("A",header.contentDescription.toString())
            assertNotSame(initial,view.background)
            val normal=view.background
            view.refreshHighlight();assertSame(normal,view.background)
            view.background=android.graphics.drawable.ColorDrawable(android.graphics.Color.RED)
            view.refreshHighlight()
            assertTrue(view.background is android.graphics.drawable.GradientDrawable)
            fresh=true;view.refreshHighlight()
            assertNotSame(normal,view.background)
        }
    }
}
