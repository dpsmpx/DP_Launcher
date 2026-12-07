// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.ComponentName
import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WidgetBindingStateTest{
    private fun isolated(test:(WidgetBindingState,()->WidgetBindingState)->Unit){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val name="widget-test-"+java.util.UUID.randomUUID()
        val open={WidgetBindingState(context.getSharedPreferences(name,Context.MODE_PRIVATE))}
        try{test(open(),open)}finally{context.deleteSharedPreferences(name)}
    }
    @Test fun pendingAndActiveSurviveReopen(){
        isolated{state,open->
            val component=ComponentName("test.provider","test.provider.Widget")
            assertTrue(state.begin(123,component));assertTrue(state.stage(1))
            val restored=open();assertEquals(123,restored.pending());assertEquals(component,restored.component());assertEquals(1,restored.stage())
            assertTrue(restored.stage(2));assertTrue(restored.complete())
            val active=open();assertEquals(123,active.active());assertEquals(-1,active.pending());assertNull(active.component())
            assertTrue(active.resize(256));assertEquals(256,open().height())
            assertTrue(active.clearActive());assertEquals(-1,open().active())
        }
    }
    @Test fun rejectsInvalidAndConcurrentAssignments(){
        isolated{state,open->
            val component=ComponentName("test.provider","test.provider.Widget")
            assertFalse(state.begin(-1,component));assertFalse(state.complete());assertFalse(state.resize(160))
            assertTrue(state.begin(123,component));assertFalse(state.begin(456,component));assertFalse(state.stage(9))
            assertTrue(state.clearPending());assertEquals(-1,open().pending())
            assertTrue(state.begin(456,component));assertTrue(state.complete())
            assertFalse(state.begin(789,component));assertFalse(state.resize(321))
        }
    }
}
