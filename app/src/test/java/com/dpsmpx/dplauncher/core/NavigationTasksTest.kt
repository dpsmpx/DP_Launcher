// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class NavigationTasksTest {
    private val prefix = "ACTIVITY MANAGER RECENT TASKS (dumpsys activity recents)\n  Recent tasks:\n"
    private val one = "  * Recent #0: Task{ae7 #34 type=standard A=10123:other.affinity}\n" +
        "    userId=0 effectiveUid=u0a123 mCallingUid=u0a123\n    mActivityComponent=sample.app/.Doc\n"
    private val two = "  * Recent #1: TaskRecord{ce4 #35 A=sample.app U=0 StackId=1 sz=0}\n" +
        "    userId=0 effectiveUid=10123 mCallingUid=1000\n    realActivity=sample.app/.Main\n"
    private val task = NavigationTask(0,34,"ae7","sample.app/.Doc",10123)
    private val stack = "RootTask id=34 bounds=[0,0][100,100] displayId=0 userId=0\n" +
        "  taskId=34: sample.app/.Doc bounds=[0,0][100,100] userId=0 visible=true\n"

    @Test fun preservesDocumentIdentityAndUnloadedEntriesWithoutAssumingAffinity() {
        val list = requireNotNull(NavigationTasks.parse(prefix+one+two,0)).tasks
        assertEquals(task,list.first())
        assertEquals(listOf(34,35),list.map { it.id })
        assertEquals(1,list.groupBy { it.pkg }.size)
        assertTrue(requireNotNull(NavigationTasks.parse(prefix+one,10)).tasks.isEmpty())
        assertTrue(requireNotNull(NavigationTasks.parse(prefix+one.replace("u0a123","u10a123"),0)).tasks.isEmpty())
    }

    @Test fun malformedOrDuplicateDumpsFailClosed() {
        for (dump in listOf("", "Permission denied",prefix,prefix+one.substringBefore("userId="),
            prefix+one+one,prefix+one+two.replace("#35","#34"),prefix+one.replace("ae7","?"),
            prefix+one.replace("sample.app","sample.app;id"))) assertNull(NavigationTasks.parse(dump,0))
    }

    @Test fun excludesHomeAndHiddenEntriesWithoutClaimingTheyWereRemoved() {
        for (entry in listOf(one.replace("standard","home"),one+"    intent={flg=0x10800000}\n")) {
            val snapshot = requireNotNull(NavigationTasks.parse(prefix+entry,0))
            assertTrue(snapshot.tasks.isEmpty())
            assertTrue(34 in snapshot.allIds)
        }
    }

    @Test fun onlyStandaloneRootWithSameAppAndUserMayBeRemoved() {
        assertTrue(NavigationTasks.standalone(stack,task,35))
        for (api in listOf(26,30,37)) assertFalse(NavigationTasks.standalone(stack,task,api))
        for (dump in listOf(stack+stack,stack+"  taskId=35: other.app/.B userId=0 visible=true",
            stack.replace("userId=0","userId=10"),stack.replace("sample.app","sample.apps"),
            stack.replace("id=34","id=35"),stack.replace("displayId=0","displayId=1")))
            assertFalse(NavigationTasks.standalone(dump,task,35))
    }

    @Test fun exitAndFocusRequireIndependentEvidence() {
        assertTrue(NavigationTasks.uidGone("  UID\n0\n1001\n",10123))
        for (line in listOf("UID\n0\n10123","UID","UID\nroot","UID\n1000","error"))
            assertFalse(NavigationTasks.uidGone(line,10123))
        val active = "  topResumedActivity=ActivityRecord{abcd u0 sample.app/.Doc t34}"
        assertTrue(NavigationTasks.focused(active,task))
        assertTrue(NavigationTasks.focused(active.replace("topResumedActivity=","mResumedActivity: "),task))
        assertFalse(NavigationTasks.focused(active,task.copy(id=3)))
        assertFalse(NavigationTasks.focused(active,task.copy(user=1)))
        assertFalse(NavigationTasks.focused("Setting focus to task 34",task))
    }

    @Test fun globalResumedActivityDisambiguatesTwoVisibleWindows() {
        val both = "    topResumedActivity=ActivityRecord{abcd u0 sample.app/.Doc t34}\n" +
            "    topResumedActivity=ActivityRecord{ef12 u0 other.app/.Main t35}\n"
        val focused = "  ResumedActivity: ActivityRecord{abcd u0 sample.app/.Doc t34}\n"
        assertTrue(NavigationTasks.focused(both+focused,task))
        assertTrue(NavigationTasks.focused(focused,task))
        assertFalse(NavigationTasks.focused(both,task))
        assertFalse(NavigationTasks.focused(both+focused,task.copy(id=35)))
        assertFalse(NavigationTasks.focused(both+focused+focused,task))
        assertFalse(NavigationTasks.focused(both+focused.replace("u0","u10"),task))
        assertFalse(NavigationTasks.focused(both.substringBefore('\n')+"\n  ResumedActivity: unknown",task))
    }

    @Test fun deniedDelayedOrUnexpectedRootPromptsReceiveNoAcknowledgement() {
        val reply = java.io.ByteArrayOutputStream()
        fun read(data: String, allowed: Boolean) = NavigationTaskPipe.read(data.reader(),reply) { allowed }
        assertNull(read("permission denied",true))
        assertNull(read("DP_READY",true))
        assertNull(read("DP_READY\n",false))
        assertEquals(0,reply.size())
        assertEquals("data",read("DP_READY\ndata",true))
        assertEquals("GO\n",reply.toString())
        assertNull(read("DP_READY\n"+"x".repeat(NavigationTaskPipe.LIMIT+1),true))
    }

    @Test fun onlyValidPackageAndNumericArgumentsCanReachCommands() {
        for (pkg in listOf("-x","a..b","a.b\n","a.b;id","a.b && reboot","a.b/sub","\$(id)","a.b.*")) {
            assertThrows(IllegalArgumentException::class.java) { TaskCommand.Stop(0,pkg) }
        }
        assertThrows(IllegalArgumentException::class.java) { TaskCommand.Focus(-1) }
        assertThrows(IllegalArgumentException::class.java) { TaskCommand.Remove(0) }
        assertEquals("/system/bin/am force-stop --user 10 com.example_2",TaskCommand.Stop(10,"com.example_2").command)
    }
}
