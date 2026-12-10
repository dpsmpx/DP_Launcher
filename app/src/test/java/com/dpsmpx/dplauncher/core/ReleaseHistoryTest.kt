// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class ReleaseHistoryTest{
    private fun note(code:Long)=ReleaseNote(code,"0.1.5-dev."+code,listOf("English"),listOf("Русский"))
    @Test fun intervalIsExclusiveOfInstalledAndInclusiveOfTarget(){
        val notes=listOf(note(68),note(61),note(65),note(62),note(69))
        assertEquals(listOf(62L,65L,68L),ReleaseHistory.since(notes,61,68).map{it.code})
        assertTrue(ReleaseHistory.since(notes,68,68).isEmpty())
    }
    @Test fun invalidOrUnsafeNotesAndLinks(){
        assertTrue(ReleaseHistory.valid(note(68)))
        assertFalse(ReleaseHistory.valid(note(68).copy(ru=emptyList())))
        assertFalse(ReleaseHistory.valid(note(68).copy(en=listOf("a\nb"))))
        assertFalse(ReleaseHistory.valid(note(68).copy(en=listOf("a".repeat(351)))))
        assertTrue(ReleaseHistory.changelog("ru","v0.1.5-dev.68").endsWith("/docs/CHANGELOG.md"))
        assertTrue(ReleaseHistory.changelog("en","v0.1.5-dev.68").endsWith("/docs/CHANGELOG.en.md"))
        assertTrue(runCatching{ReleaseHistory.changelog("en","../evil")}.isFailure)
    }
}
