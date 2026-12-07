// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.util.Xml
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.StringReader
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class IconPackTest{
    private fun parser(xml:String)=Xml.newPullParser().apply{setInput(StringReader(xml))}
    @Test fun normalizesShortComponentAndKeepsFirstMapping(){
        val xml="""<resources>
            <item component="ComponentInfo{com.example/.Main}" drawable="first_icon"/>
            <item component="ComponentInfo{com.example/com.example.Main}" drawable="second"/>
            <item component="ComponentInfo{com.example/.Other}" drawable="other"/>
            </resources>"""
        assertEquals(mapOf("com.example/com.example.Main" to "first_icon","com.example/com.example.Other" to "other"),IconPack.parse(parser(xml)))
    }
    @Test fun ignoresMalformedAndUnsupportedMappings(){
        val xml="""<resources>
            <item component="invalid" drawable="icon"/>
            <item component="ComponentInfo{com.example/.Main}" drawable="../escape"/>
            <item component="ComponentInfo{com.example/.Main}"/>
            <calendar component="ComponentInfo{com.example/.Main}" prefix="day_"/>
            </resources>"""
        assertTrue(IconPack.parse(parser(xml)).isEmpty())
    }
    @Test fun rejectsOversizedMappingOrEventCount(){
        val xml="""<resources><item component="ComponentInfo{com.example/.Main}" drawable="icon"/></resources>"""
        assertTrue(runCatching{IconPack.parse(parser(xml),maxEvents=1)}.isFailure)
        assertTrue(runCatching{IconPack.parse(parser(xml),maxMappings=0)}.isFailure)
    }
}
