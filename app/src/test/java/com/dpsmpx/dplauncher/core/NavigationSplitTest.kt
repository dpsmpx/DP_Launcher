// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class NavigationSplitTest {
    private val first = NavigationTask(0,51,"aa","qa.app/.One",10100)
    private val second = first.copy(id=52,token="bb",component="qa.app/.Two")
    private val pair = SplitPair(first,second)
    private val snapshot = NavigationTasks.Snapshot(listOf(second,first),setOf(52,51),setOf(51,52))
    private val commandHelp = """
        SERVICE com.android.systemui/.SystemUIService
          Window Manager Shell commands:
            splitscreen
              moveToSideStage <taskId> <SideStagePosition>
              switchSplitPosition
              exitSplitScreen <taskId>
            help
    """.trimIndent()
    private val full = "[0,0][1000,2000]"
    private fun root(id: Int) = "RootTask id=$id bounds=$full displayId=0 userId=0\n" +
        " configuration={ winConfig={ mWindowingMode=fullscreen mActivityType=standard } }\n"
    private fun child(task: NavigationTask, box: String, shown: Boolean = true) =
        "  taskId=${task.id}: ${task.component} bounds=$box userId=0 visible=$shown\n"
    private val top = "[0,0][1000,900]"
    private val bottom = "[0,916][1000,2000]"
    private val active = root(99)+child(second,bottom)+child(first,top)
    private val separate = root(52)+child(second,full,false)+root(51)+child(first,full)
    private fun layout(text: String) = NavigationSplit.layout(text,snapshot,0)

    @Test fun requiresAdvertisedEntrySwapAndExitInTheSameGroup() {
        for (api in listOf(35,36)) assertTrue(NavigationSplit.supported(commandHelp,api))
        for (api in listOf(26,31,34,37)) assertFalse(NavigationSplit.supported(commandHelp,api))
        for (line in listOf("splitscreen","exitSplitScreen","switchSplitPosition","moveToSideStage"))
            assertFalse(NavigationSplit.supported(commandHelp.replace(line,""),35))
        assertFalse(NavigationSplit.supported(commandHelp.replace("  exitSplitScreen","other\n      exitSplitScreen"),35))
        assertThrows(IllegalArgumentException::class.java) { TaskCommand.Split(0) }
        assertThrows(IllegalArgumentException::class.java) { TaskCommand.ExitSplit(-1) }
        assertTrue(TaskCommand.Split(52).command.endsWith("splitscreen moveToSideStage 52 1"))
    }

    @Test fun onlyLiveResizableTasksAreCandidates() {
        val recent = "ACTIVITY MANAGER RECENT TASKS (dumpsys activity recents)\n" +
            "  * Recent #0: Task{aa #51 type=standard A=qa.app}\n" +
            "    userId=0 effectiveUid=10100 mCallingUid=2000\n    mActivityComponent=qa.app/.One\n" +
            "    Activities=[ActivityRecord{abc u0 qa.app/.One t51}]\n" +
            "    mResizeMode=RESIZE_MODE_RESIZEABLE mSupportsPictureInPicture=false isResizeable=true\n"
        assertEquals(setOf(51),NavigationTasks.parse(recent,0)?.resizable)
        for (changed in listOf(recent.replace("ActivityRecord","unknown"),recent.replace("=true","=false"),
            recent.replace("MODE_RESIZEABLE","MODE_UNRESIZEABLE"),recent.replace("MODE_RESIZEABLE","MODE_FORCE_RESIZEABLE"))) {
            assertEquals(listOf(first),NavigationTasks.parse(changed,0)?.tasks)
            assertTrue(requireNotNull(NavigationTasks.parse(changed,0)).resizable.isEmpty())
        }
    }

    @Test fun checksBothIdentitiesAndActualGeometryForEachOperation() {
        val initial = requireNotNull(layout(separate))
        val enter = SplitRequest(pair,SplitAction.ENTER)
        assertTrue(initial.permits(enter))
        assertFalse(initial.confirms(enter))
        assertFalse(initial.permits(enter.copy(pair=pair.copy(first=first.copy(token="ff")))))
        assertFalse(requireNotNull(layout(separate.replace("fullscreen","freeform"))).permits(enter))
        val split = requireNotNull(layout(active))
        assertTrue(split.confirms(enter))
        assertFalse(split.permits(enter))
        val swap = SplitRequest(pair,SplitAction.SWAP)
        assertTrue(split.permits(swap))
        assertFalse(split.confirms(swap))
        val switched = requireNotNull(layout(root(99)+child(first,"[510,0][1000,2000]")+child(second,"[0,0][494,2000]")))
        assertTrue(switched.confirms(swap))
        assertFalse(switched.permits(swap))
        assertTrue(initial.confirms(SplitRequest(pair,SplitAction.EXPAND_FIRST)))
        assertFalse(initial.confirms(SplitRequest(pair,SplitAction.EXPAND_SECOND)))
    }

    @Test fun rejectsOverlappingAmbiguousOrForeignWindows() {
        for (invalid in listOf(active.replace(top,full),active.replace(bottom,"[0,916][1000,2002]"),
            active.replace("visible=true","visible=false"),active.replace("qa.app/.Two","qa.wrong/.Two"),
            active.replace("userId=0","userId=10"),active.replace("displayId=0","displayId=1"),
            active+child(second,top),active+active,active.replace("taskId=52","taskId=51"),"Permission denied")) {
            assertNull(layout(invalid)?.active)
        }
        assertNull(NavigationSplit.layout(active,snapshot.copy(resizable=setOf(52)),0))
        assertThrows(IllegalArgumentException::class.java) { SplitPair(first,first) }
        assertThrows(IllegalArgumentException::class.java) { SplitPair(first,second.copy(user=1)) }
    }
}
