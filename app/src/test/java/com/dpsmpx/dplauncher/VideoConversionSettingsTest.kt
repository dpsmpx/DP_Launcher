// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import com.dpsmpx.dplauncher.core.VideoConversionOptions
import org.junit.Assert.*
import org.junit.Test

class VideoConversionSettingsTest{
    @Test fun defaultsAndInvalidTypes(){
        val expected=VideoConversionOptions()
        val actual=VideoConversionSettings.restore(emptyMap<String,Any>(),1080,1920)
        assertEquals(expected,actual.first)
        assertEquals(expected.dimensions(1080,1920),actual.second)
        assertEquals(actual,VideoConversionSettings.restore(mapOf("scaleIndex" to "bad","fpsIndex" to true,
            "rateIndex" to 3L,"fitIndex" to "bad","width" to 1L),1080,1920))
    }
    @Test fun clampsIndicesAndHonorsExplicitDimensions(){
        val (options,size)=VideoConversionSettings.restore(mapOf("scaleIndex" to 99,"fpsIndex" to -9,
            "rateIndex" to 99,"fitIndex" to 1,"width" to 128,"height" to 192),1920,1080)
        assertEquals(VideoConversionOptions(50,10,12000,false),options)
        assertEquals(128 to 192,size)
    }
    @Test fun invalidStoredDimensionsUseCurrentBounds(){
        val options=VideoConversionOptions(scale=75)
        for(values in listOf(mapOf("width" to 63,"height" to 64),mapOf("width" to Int.MAX_VALUE,"height" to 64),
            mapOf("width" to 128,"height" to 0))){
            assertEquals(options to options.dimensions(1920,1080),
                VideoConversionSettings.restore(values+("scaleIndex" to 1),1920,1080))
        }
    }
}
