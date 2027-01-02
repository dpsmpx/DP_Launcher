// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class NavigationFreeformTest {
    private val task = NavigationTask(0,51,"aa","qa.app/.One",10100)
    private val screen = WindowBox(0,0,320,640)
    private val box = WindowBox(32,128,288,512)
    private val window = TaskWindow(task,box,true,true)
    private val full = TaskWindow(task,screen,false,true)

    @Test fun oneLiveActivityOnTheDefaultDisplayOnly() {
        val recent = "ACTIVITY MANAGER RECENT TASKS (dumpsys activity recents)\n" +
            "  * Recent #0: Task{aa #51 type=standard A=qa.app}\n" +
            "    userId=0 effectiveUid=10100 mCallingUid=2000\n    mActivityComponent=qa.app/.One\n" +
            "    intent={act=android.intent.action.MAIN cat=[android.intent.category.LAUNCHER] flg=0x10000000 cmp=qa.app/.One}\n" +
            "    Activities=[ActivityRecord{abc u0 qa.app/.One t51}]\n" +
            "    mResizeMode=RESIZE_MODE_RESIZEABLE mSupportsPictureInPicture=false isResizeable=true\n"
        val stacks = "RootTask id=51 bounds=[32,128][288,512] displayId=0 userId=0\n" +
            " configuration={ winConfig={ mWindowingMode=freeform mActivityType=standard } }\n" +
            "  taskId=51: qa.app/.One bounds=[32,128][288,512] userId=0 visible=true\n"
        val snapshot = requireNotNull(NavigationTasks.parse(recent,0))
        assertEquals(setOf(51),snapshot.singleLauncher)
        fun layout(stack: String) = requireNotNull(NavigationSplit.layout(stack,snapshot,0))
        assertEquals(window,layout(stacks).windows[task])
        assertTrue(layout(stacks).available.isEmpty())
        assertNull(layout(stacks).active)
        for (other in listOf(stacks.replace("freeform","pinned"),stacks.replace("standard","home"),
            stacks.replace("id=51","id=60"),stacks.replace("displayId=0","displayId=1"),
            stacks.replaceFirst("[32,128]","[32,127]"),stacks.replace("userId=0","userId=10")))
            assertTrue(layout(other).windows.isEmpty())
        for (changed in listOf(recent.replace("t51}","t52}"),recent.replace("u0 ","u1 "),
            recent.replace(".MAIN",".VIEW"),recent.replace("flg=","dat=file:/doc flg="),
            recent.replace("0x10000000","0x10080000"),recent.replace("cmp=qa.app/.One","cmp=qa.app/.Other"),
            recent.replace("t51}]","t51}, ActivityRecord{ef u0 qa.app/.One t51}]"),
            recent.replace(" u0 qa.app/.One"," u0 qa.app/.Two"),recent.replace("=true","=false")))
            assertTrue(requireNotNull(NavigationTasks.parse(changed,0)).singleLauncher.isEmpty())
    }

    @Test fun rejectUnsafeCommandsAndCoordinates() {
        assertTrue(NavigationFreeform.launcherIntent("    intent={act=android.intent.action.MAIN " +
            "cat=[android.intent.category.LAUNCHER] flg=0x10200000 pkg=qa.app cmp=qa.app/.One bnds=[0,0][96,96]}",
            task.component))
        assertTrue(NavigationFreeform.safeComponent("qa.app/qa.app.Main"))
        assertTrue(TaskCommand.WindowMode(task,true).command.contains("--task 51 --windowingMode 5 "))
        assertTrue(TaskCommand.WindowMode(task,false).command.endsWith(" -n qa.app/.One"))
        assertEquals("/system/bin/am task resize 51 32 128 288 512",TaskCommand.Resize(51,box).command)
        for (component in listOf("qa.app","qa.app/","qa.app/.A\$B","qa.app/.One;id","qa.app/.A\n",
            "qa.app/.A/B","qa.app/.One -f 1","qa..app/.One"))
            assertThrows(IllegalArgumentException::class.java) { TaskCommand.WindowMode(task.copy(component=component),true) }
        assertThrows(IllegalArgumentException::class.java) { TaskCommand.Resize(0,box) }
        assertThrows(IllegalArgumentException::class.java) { WindowBox(-1,0,100,100) }
        assertThrows(IllegalArgumentException::class.java) { WindowBox(0,0,0,100) }
    }

    @Test fun stableTaskAndRealVisibleGeometryAreRequired() {
        val enter = WindowRequest(full,WindowMove.FLOAT)
        val change = WindowRequest(window,WindowMove.SMALL)
        val expand = WindowRequest(window,WindowMove.EXPAND)
        assertTrue(enter.permits(full))
        assertFalse(enter.permits(window))
        assertTrue(enter.confirmed(window,screen,null))
        assertFalse(enter.confirmed(full,screen,null))
        assertTrue(expand.confirmed(full,screen,null))
        assertFalse(expand.confirmed(full.copy(box=box),screen,null))
        assertFalse(change.copy(previous=window.copy(visible=false)).permits(window.copy(visible=false)))
        assertTrue(change.confirmed(window,screen,box))
        for (w in listOf(null,window.copy(visible=false),window.copy(box=screen),window.copy(box=box.copy(bottom=999)),
            window.copy(task=task.copy(token="bb")),window.copy(task=task.copy(user=1)),
            window.copy(task=task.copy(uid=10101)),window.copy(task=task.copy(id=52)))) {
            assertFalse(change.permits(w))
            assertFalse(change.confirmed(w,screen,box))
            assertFalse(enter.confirmed(w,screen,null))
        }
        assertFalse(change.confirmed(window,screen,box.copy(bottom=513)))
    }

    @Test fun placementsFitPortraitLandscapeAndOffsetScreens() {
        assertNull(NavigationFreeform.place(screen,WindowMove.TOP_LEFT))
        assertNull(NavigationFreeform.place(WindowBox(0,0,200,600),WindowMove.FLOAT))
        assertEquals(box,NavigationFreeform.place(screen,WindowMove.FLOAT))
        for (display in listOf(screen,WindowBox(42,35,1084,662),WindowBox(0,0,641,641))) {
            fun place(move: WindowMove) = requireNotNull(NavigationFreeform.place(display,move,box))
            val small = place(WindowMove.SMALL)
            val large = place(WindowMove.LARGE)
            val first = place(WindowMove.TOP_LEFT)
            val last = place(WindowMove.BOTTOM_RIGHT)
            assertTrue(small.inside(large))
            assertTrue(first.x <= last.x && first.y <= last.y)
            assertEquals(first.width,last.width)
            assertEquals(first.height,last.height)
            assertTrue(listOf(first,last,small,large).all { it.inside(display) && it != display })
        }
    }
}
