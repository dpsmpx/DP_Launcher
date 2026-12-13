// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class UsageConsentStateTest{
    private val first=mapOf("app:a" to LaunchStat(1,10))
    private val second=mapOf("app:b" to LaunchStat(2,20))
    @Test fun initialAndCurrentPublication(){
        val state=UsageConsentState()
        assertTrue(state.snapshot.isEmpty())
        state.publish(state.capture(),true,first)
        assertEquals(first,state.snapshot)
    }
    @Test fun invalidateClearsAndRejectsLatePublication(){
        val state=UsageConsentState()
        val old=state.capture()
        state.publish(old,true,first)
        state.invalidate()
        assertTrue(state.snapshot.isEmpty())
        state.publish(old,true,second)
        assertTrue(state.snapshot.isEmpty())
    }
    @Test fun staleResultCannotReplaceNewerConsentSnapshot(){
        val state=UsageConsentState()
        val old=state.capture()
        state.invalidate()
        state.publish(state.capture(),true,second)
        state.publish(old,true,first)
        assertEquals(second,state.snapshot)
    }
    @Test fun permissionLossRejectsOutstandingGeneration(){
        val state=UsageConsentState()
        val old=state.capture()
        state.publish(old,true,first)
        state.publish(old,false,second)
        assertTrue(state.snapshot.isEmpty())
        state.publish(old,true,first)
        assertTrue(state.snapshot.isEmpty())
    }
    @Test fun unchangedSnapshotKeepsIdentityAndEmptyCurrentResultClears(){
        val state=UsageConsentState()
        val epoch=state.capture()
        state.publish(epoch,true,first)
        val saved=state.snapshot
        state.publish(epoch,true,first.toMap())
        assertSame(saved,state.snapshot)
        state.publish(epoch,true,emptyMap())
        assertTrue(state.snapshot.isEmpty())
    }
    @Test fun sourceMutationDoesNotChangePublishedData(){
        val state=UsageConsentState()
        val mutable=first.toMutableMap()
        state.publish(state.capture(),true,mutable)
        mutable.clear()
        assertEquals(first,state.snapshot)
    }
}
