// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.Workspace
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class IconOverrideTest{
    @Test fun portableChoicesRoundTrip(){
        val choices=mapOf("app:com.test.one" to IconOverride(null,null),"app:com.test.two" to IconOverride("com.pack.test","camera_blue"))
        val raw=IconOverrideCodec.encode(choices)
        assertEquals(choices,IconOverrideCodec.decode(raw))
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val documents=BackupDocuments(context,WorkspaceStore(context))
        val backup=documents.encodeSettings(Workspace(),mapOf("iconOverrides" to raw))
        assertEquals(raw,documents.decode(backup).settings["iconOverrides"])
    }
    @Test fun invalidInputAndProfileOverrideRejected(){
        val invalid=listOf(
            """{"profile:local:0:com.test.app":{"mode":"system"}}""",
            """{"app:com.test.app":{"mode":"pack","pack":"../bad","drawable":"icon"}}""",
            """{"app:com.test.app":{"mode":"pack","pack":"com.pack.test","drawable":"../bad"}}""",
            """{"app:com.test.app":{"mode":"unknown"}}""",
            """{"app:com.test.app":{"mode":"system","drawable":"extra"}}"""
        )
        invalid.forEach{assertTrue(runCatching{IconOverrideCodec.decode(it)}.isFailure)}
    }
    @Test fun packLimitAndDefaultAreEnforced(){
        val choices=(1..17).associate{"app:com.test.app$it" to IconOverride("com.pack.p$it","icon")}
        assertTrue(runCatching{IconOverrideCodec.encode(choices)}.isFailure)
        assertEquals(emptyMap<String,IconOverride>(),IconOverrideCodec.decode("{}"))
    }
}
