// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test
class SceneExpressionTest{
    @Test fun precedenceAndFunctions(){
        fun calc(s:String)=SceneExpression.parse(s,false).evaluate(0.0)
        assertEquals(7.0,calc("1+2*3"),1e-8)
        assertEquals(9.0,calc("(1+2)*3"),1e-8)
        assertEquals(.5,calc("min(abs(-.5),max(.3,.7))"),1e-8)
        assertEquals(1.0,calc("sin(.25)"),1e-8)
        assertEquals(-1.0,calc("clamp(-2)"),1e-8)
        assertEquals(0.0,calc("1/0"),1e-8)
        assertEquals(1000.0,calc("999*999"),1e-8)
    }
    @Test fun boundedPhaseAndDeterminism(){
        val e=SceneExpression.parse("sin(p)*.5+cos(p*2)*.25",true)
        for(i in -100..100){
            val p=i/17.0
            assertTrue(e.motion(p) in -1f..1f)
            assertEquals(e.motion(p),e.motion(p+10),.0001f)
        }
        assertEquals(.25f,e.motion(Double.NaN),.0001f)
    }
    @Test fun rejectsComplexOrUnknownExpressions(){
        for(s in listOf("p","exec(1)","1e3","1/","sin(1,2)","min(1)","1;2",".".repeat(2),"(".repeat(9)+"1"+")".repeat(9),"1+".repeat(40)+"1","+".repeat(20)+"1","1".repeat(129)))
            assertTrue(s,runCatching{SceneExpression.parse(s,false)}.isFailure)
    }
    @Test fun integratesWithAllPrimitiveMotionAndPreservesLegacy(){
        val prefix="DPW 1\nbackground #000000 #ffffff\n"
        val scene=WallpaperDsl.parse(prefix+"circle calc(1/2) .5 calc(.1*2) #ffffff .2 0 4 expr(sin(p))\n"+
            "image 1 .5 .5 .2 .2 calc(1/2) .1 0 4 expr(cos(p))\n"+
            "particles 2 .5 .5 .01 #ffffff .1 .1 4 expr(sin(p))")
        assertEquals(.5f,scene.shapes[0].x,.0001f)
        assertEquals(.2f,scene.shapes[0].w,.0001f)
        assertEquals(1f,scene.shapes[0].offset(1.0),.0001f)
        assertEquals(1f,scene.shapes[1].offset(0.0),.0001f)
        assertEquals(1f,scene.shapes[2].offsetY(0.0),.0001f)
        assertEquals(-1f,scene.shapes[3].offsetY(0.0),.0001f)
        assertTrue(runCatching{WallpaperDsl.parse(prefix+"circle calc(p) .5 .1 #ffffff")}.isFailure)
        assertTrue(runCatching{WallpaperDsl.parse(prefix+"circle calc(2+2) .5 .1 #ffffff")}.isFailure)
        assertEquals(scene,WallpaperDsl.parse(prefix+"circle calc(1/2) .5 calc(.1*2) #ffffff .2 0 4 expr(sin(p))\n"+
            "image 1 .5 .5 .2 .2 calc(1/2) .1 0 4 expr(cos(p))\n"+
            "particles 2 .5 .5 .01 #ffffff .1 .1 4 expr(sin(p))"))
    }
}
