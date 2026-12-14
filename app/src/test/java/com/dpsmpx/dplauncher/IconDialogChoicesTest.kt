// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import org.junit.Assert.*
import org.junit.Test

class IconDialogChoicesTest{
    @Test fun explicitSystemOverrideDiffersFromInheritance(){
        assertEquals(IconChoiceMode.INHERIT,IconChoiceMode.from(null))
        assertEquals(IconChoiceMode.SYSTEM,IconChoiceMode.from(IconOverride(null,null)))
        assertEquals(IconChoiceMode.PACK,IconChoiceMode.from(IconOverride("org.example.pack","icon")))
    }
    @Test fun missingPackIsNotSilentlyReplaced(){
        val choices=IconPackChoices.global(listOf("org.example.pack" to "Pack"),"System","org.missing.pack")
        assertTrue(choices.missing)
        assertEquals(-1,choices.selectedIndex)
        assertEquals(listOf("","org.example.pack"),choices.ids)
        assertEquals(listOf("System","Pack (org.example.pack)"),choices.names)
    }
    @Test fun systemAndInstalledPackSelectionAreStable(){
        val packs=listOf("org.a.pack" to "Same","org.b.pack" to "Same")
        assertEquals(0,IconPackChoices.global(packs,"System","").selectedIndex)
        val choice=IconPackChoices.global(packs,"System","org.b.pack")
        assertFalse(choice.missing);assertEquals(2,choice.selectedIndex)
        assertEquals("Same (org.b.pack)",choice.names[2])
    }
    @Test fun dockLimitRejectsNewChoiceButAllowsReplacement(){
        val ids=(0..13).map{"app:$it"}
        val draft=DockSelection(ids,ids.take(12))
        assertFalse(draft.set(12,true));assertEquals(ids.take(12),draft.wanted())
        assertTrue(draft.set(0,false));assertTrue(draft.set(12,true))
        assertEquals(ids.drop(1).take(12),draft.wanted())
        assertFalse(draft.set(99,true))
    }
    @Test fun dockPreservesPriorOrderAndCopiesChecks(){
        val draft=DockSelection(listOf("a","b","c","d"),listOf("b","a"))
        val checks=draft.checks();checks[0]=false
        assertEquals(listOf("a","b"),draft.wanted())
        draft.set(2,true)
        assertEquals(listOf("b","a","c"),DockSelection.ordered(listOf("b","a","gone"),draft.wanted()))
        assertEquals(12,DockSelection.ordered(emptyList(),(1..20).map{it.toString()}).size)
    }
}
