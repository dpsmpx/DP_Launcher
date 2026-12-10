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
    @Test fun truncatedHistoryHasConservativeCoverageFloor(){
        val notes=listOf(note(65),note(68))
        assertEquals(64L,ReleaseHistory.coverageFloor(notes,null))
        assertEquals(63L,ReleaseHistory.coverageFloor(notes,63))
        assertEquals(64L,ReleaseHistory.coverageFloor(notes,68))
        assertEquals(64L,ReleaseHistory.coverageFloor(notes,-1))
        assertNull(ReleaseHistory.coverageFloor(emptyList(),63))
    }
    @Test fun observedVersionChangesOnlyOnActualLaunch(){
        val a=ObservedVersion(65,"0.1.5-dev.65")
        val b=ObservedVersion(69,"0.1.5-dev.69")
        val fresh=InstalledHistoryState(null,null).observe(a)
        assertEquals(a,fresh.current);assertNull(fresh.previous)
        val upgraded=fresh.observe(b)
        assertEquals(a,upgraded.previous);assertEquals(b,upgraded.current)
        assertEquals(upgraded,upgraded.observe(b))
        assertNull(upgraded.observe(a).previous)
        assertNull(upgraded.observe(b.copy(name="0.1.5")).previous)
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
