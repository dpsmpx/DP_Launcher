// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.view.View
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.WidgetGridCell
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WidgetScrollPoolTest{
    @Test fun clearingPoolPreservesVisibleCellsAndWidgetHost(){
        val inst=InstrumentationRegistry.getInstrumentation()
        inst.runOnMainSync{
            val ctx=inst.targetContext
            val widget=View(ctx)
            val grid=WidgetScrollGrid(ctx,4,100,40,listOf(WidgetGridCell(1,0,2,2) to widget),
                cellType={0},makeCell={_,old->old ?: View(ctx)},beforeRecycle={})
            fun layout(h:Int){
                grid.measure(View.MeasureSpec.makeMeasureSpec(160,View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY))
                grid.layout(0,0,160,h)
            }
            layout(400);grid.scrollTo(0,80);layout(400)
            assertTrue(grid.visibleCells().isNotEmpty())
            layout(80);grid.scrollTo(0,120);layout(80)
            val visible=grid.visibleCells().toMap()
            val parent=widget.parent
            val y=grid.scrollY
            grid.releasePool()
            assertEquals(0,grid.pooledCount())
            assertEquals(visible,grid.visibleCells())
            assertSame(parent,widget.parent)
            assertEquals(y,grid.scrollY)
            grid.scrollTo(0,800);layout(80)
            assertTrue(grid.visibleCells().isNotEmpty())
            assertSame(parent,widget.parent)
        }
    }
}
