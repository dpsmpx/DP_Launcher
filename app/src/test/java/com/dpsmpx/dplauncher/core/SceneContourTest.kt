// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class SceneContourTest {
    private val header = "DPW 1\nbackground #000000 #000000\n"
    private fun parse(body: String) = WallpaperDsl.parse(header+"contour "+body)
    private fun trace(layer: SceneContour, seconds: Double): List<Float> {
        val points = ArrayList<Float>()
        ContourGrid().trace(layer,200,100,seconds) { a,b,c,d ->
            points.add(a); points.add(b); points.add(c); points.add(d)
        }
        return points
    }

    @Test fun presetIsAnEditableAnimatedScene() {
        val scene = WallpaperPreset.ISOLINES.scene!!
        assertEquals(WallpaperDsl.parse(WallpaperDsl.ISOLINES_EXAMPLE),scene)
        assertTrue(scene.animated)
        val layer = scene.contour!!
        val start = trace(layer,0.0)
        assertTrue(start.isNotEmpty())
        assertEquals(start,trace(layer,0.0))
        assertNotEquals(start,trace(layer,1.0))
        assertNotEquals(trace(layer,50000.0),trace(layer,50001.0))
        assertEquals(-1,layer.color(.5,.2,0.0))
        assertEquals(GradientNoise.sample(-.7,.2,.4),GradientNoise.sample(255.3,.2,.4),1e-10)
    }

    @Test fun arbitraryFieldUsesShortSideScaleAndSignedSpeed() {
        val scene = parse("x+t scale=calc(1/2) speed=-.25 level=.5 width=.02")
        val layer = scene.contour!!
        assertEquals(.02f,layer.width,0f)
        val points = trace(layer,2.0)
        assertEquals(96*4,points.size)
        assertTrue(points.filterIndexed { i,_ -> i%2==0 }.all { it==50f })
        assertFalse(parse("sin(x)+cos(y)").animated)
        assertFalse(parse("noise(x,y,t) speed=0").animated)
        assertTrue(trace(parse("1").contour!!,0.0).isEmpty())
    }

    @Test fun paletteInterpolatesAlphaAndSupportsIndependentAnimation() {
        val layer = parse("x-.3 colors=#00000000,#FFFFFF,#FF0000").contour!!
        assertEquals(0,layer.color(0.0,.4,0.0))
        assertEquals(0x80808080.toInt(),layer.color(.25,.4,0.0))
        assertEquals(-1,layer.color(.5,.4,0.0))
        assertEquals(0xffff0000.toInt(),layer.color(1.0,.4,0.0))
        val scene = parse("y-.5 colors=#FFFFFF,#000000 mix=sin(x+y-t)")
        assertTrue(scene.animated)
        assertEquals(0xff000000.toInt(),scene.contour!!.color(.25,0.0,0.0))
        assertEquals(-1,scene.contour.color(.25,0.0,.5))
    }

    @Test fun validatesFieldScopeOptionsOrderingAndBudget() {
        val particles = "particles 32 .5 .5 .01 #FFFFFF .1 .1 1"
        for (command in listOf("contour", "contour p", "contour noise(x,y)", "contour x mix=x",
            "contour x scale=0", "contour x speed=11", "contour x width=-.1", "contour x a=1",
            "contour x speed=1 speed=2", "contour x colors=#000000,", "contour x\ncontour y",
            "when day contour x","contour x\nmatrix","contour x\n$particles\n$particles",
            "circle calc(x) 0 .1 #ffffff","circle 0 0 .1 #ffffff 1 1 5 expr(noise(p,p,p))")) {
            assertThrows(command,IllegalArgumentException::class.java) { WallpaperDsl.parse(header+command) }
        }
        assertEquals(1,parse("x-.5\ncircle .5 .5 .1 #FFFFFF").shapes.size)
    }
}
