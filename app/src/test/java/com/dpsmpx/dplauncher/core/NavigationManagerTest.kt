// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class NavigationManagerTest {
    private val first = NavigationTask(0,21,"aa","sample.app/.Doc",10122)
    private val second = first.copy(id=22,token="ab")
    private val third = first.copy(id=23,token="ac")
    private val ps = " UID  PID  RSS  TIME\n0 1 4000 00:01:01\n10122 441 6200 00:00:02\n1010122 555 4000 00:00:01\n"

    @Test fun appProcessesAreScopedToProfileAndKeepIndividualPids() {
        val samples = NavigationManager.processes(ps+"10122 442 2400 1-01:05:45\n",0,4096)
        assertEquals(listOf(ProcessSample(10122,441,6200,"00:00:02"),ProcessSample(10122,442,2400,"1-01:05:45")),samples)
        val other = requireNotNull(NavigationManager.processes(ps,10,16384)).single()
        assertEquals(555,other.pid)
        assertNull(other.rssKiB)
    }

    @Test fun unavailableIsDifferentFromEmptyAndDoesNotInventValues() {
        for (invalid in listOf("permission denied","UID PID RSS TIME",ps+"10122 441 0 00:00:00",ps+"interrupted"))
            assertNull(NavigationManager.processes(invalid,0,4096))
        assertTrue(requireNotNull(NavigationManager.processes(ps,3,4096)).isEmpty())
        val bad = ps.replace("6200 00:00:02","? 00:80:01")
        val sample = requireNotNull(NavigationManager.processes(bad,0,4096)).single()
        assertNull(sample.rssKiB)
        assertNull(sample.cpuTime)
    }

    @Test fun activeServicesRequireALiveRecordAndMatchingUser() {
        val dump = """ACTIVITY MANAGER SERVICES (dumpsys activity services)
  User 0 active services:
  * ServiceRecord{abc u0 sample.app/.Audio c:sample.app}
    app=ProcessRecord{abc 441:sample.app/u0a122}
    isForeground=true foregroundId=5
  * ServiceRecord{aaa u0 sample.app/.Worker}
    app=ProcessRecord{ab 442:sample.app:job/u0a122}
  * ServiceRecord{ac u0 sample.app/.Pending}
    app=null
  User 10 active services:
  * ServiceRecord{bcd u10 sample.app/.Other}
    app=ProcessRecord{abc 555:sample.app/u10a122}
  * Restarting ServiceRecord{ffff u0 sample.app/.NotActive}
    app=ProcessRecord{abc 100:sample.app/u0a122}
"""
        assertEquals(listOf(ServiceSample("sample.app",".Audio",441,true),
            ServiceSample("sample.app",".Worker",442,false)),NavigationManager.services(dump,0))
        assertEquals(555,requireNotNull(NavigationManager.services(dump,10)).single().pid)
        assertNull(NavigationManager.services("permission denied",0))
        assertNull(NavigationManager.services(dump.replace("abc u0","? u0"),0))
    }

    @Test fun partialFailureDoesNotRetryOrAddNewArrivals() {
        val plan = mutableListOf(first,second,first)
        val attempts = mutableListOf<NavigationTask>()
        val progress = mutableListOf<Pair<Int,Int>>()
        val result = removeTaskBatch(plan,{true},{n,total-> progress.add(n to total)}) {
            attempts.add(it)
            plan.add(third)
            if (it == first) throw IllegalStateException("task vanished")
            true
        }
        assertEquals(listOf(first,second),attempts)
        assertEquals(listOf(1 to 2,2 to 2),progress)
        assertEquals(BatchResult(listOf(second),listOf(first),emptyList()),result)
    }

    @Test fun revokedPermissionOrCancellationStopsRemainingRequests() {
        var enabled = true
        val result = removeTaskBatch(listOf(first,second,third),{enabled},{_,_->enabled=false}) { false }
        assertEquals(BatchResult(emptyList(),listOf(first),listOf(second,third)),result)
        val skipped = removeTaskBatch(listOf(first),{false},{_,_-> fail()}) { error("must not execute") }
        assertEquals(listOf(first),skipped.skipped)
    }
}
