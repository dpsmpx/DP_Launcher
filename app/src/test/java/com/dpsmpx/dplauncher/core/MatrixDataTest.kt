// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test
class MatrixDataTest{
    @Test fun integerGridCoversOddAndRotatedScreens(){
        for((w,h) in listOf(1080 to 2400,2400 to 1080,1091 to 491,491 to 1091,1 to 1,13 to 7,1440 to 3121)){
            val g=MatrixGrid.fit(w,h)
            assertEquals(0,g.left(0));assertEquals(w,g.left(g.columns))
            assertEquals(0,g.top(0));assertEquals(h,g.top(g.rows))
            assertTrue(g.columns*g.rows<=MatrixGrid.MAX_CELLS)
            for(c in 0 until g.columns)assertTrue(g.left(c+1)>g.left(c))
            for(row in 0 until g.rows)assertTrue(g.top(row+1)>g.top(row))
            val widths=(0 until g.columns).map{g.left(it+1)-g.left(it)}
            val heights=(0 until g.rows).map{g.top(it+1)-g.top(it)}
            assertTrue(widths.max()-widths.min()<=1);assertTrue(heights.max()-heights.min()<=1)
        }
    }
    @Test fun cachedFramesRetainDeterminismAndGeometry(){
        for((w,h) in listOf(1080 to 2400,2400 to 1080,491 to 1091,1 to 1)){
            val grid=MatrixGrid.fit(w,h)
            val frame=MatrixFrame(grid)
            val chars=frame.glyphs;val colors=frame.colors
            assertTrue(frame.update(17,100))
            val first=chars.copyOf();val firstColors=colors.copyOf()
            assertFalse(frame.update(17,100))
            assertTrue(frame.update(18,50));assertSame(chars,frame.glyphs);assertSame(colors,frame.colors)
            assertTrue(frame.update(17,100))
            assertArrayEquals(first,chars);assertArrayEquals(firstColors,colors)
            assertTrue(chars.all{it in MatrixFrame.ALPHABET})
            assertTrue(colors.all{it ushr 24==255})
            for(c in frame.x.indices)assertTrue(frame.x[c]>grid.left(c)&&frame.x[c]<grid.left(c+1))
            for(row in frame.y.indices)assertTrue(frame.y[row]>grid.top(row)&&frame.y[row]<grid.top(row+1))
            frame.update(17,0);assertTrue(colors.all{it==0xff000000.toInt()})
        }
        assertEquals(0,MatrixFrame.tick(100000,100,true))
        assertEquals(0,MatrixFrame.tick(100000,0,false))
        assertEquals(MatrixFrame.tick(123456,100,false),MatrixFrame.tick(123456+86400000,100,false))
    }
    @Test fun cachedPaletteMatchesOriginalFrameFormula(){
        fun hash(x:Int):Int{
            var v=x;v=(v xor (v ushr 16))*0x45d9f3b;v=(v xor (v ushr 16))*0x45d9f3b
            return (v xor (v ushr 16)) and Int.MAX_VALUE
        }
        for(grid in listOf(MatrixGrid.fit(1080,2400),MatrixGrid.fit(2400,1080),MatrixGrid.fit(1,1))){
            val frame=MatrixFrame(grid)
            for(level in listOf(0,1,15,50,100,15))for(tick in listOf(0,1,17,200,999999)){
                frame.update(tick,level)
                for(col in 0 until grid.columns){
                    val seed=hash(col+127)
                    val length=4+seed%maxOf(1,grid.rows/2)
                    val cycle=grid.rows+length+4+seed%11
                    val step=tick.toLong()*(1+seed%3)/2+seed%cycle
                    val head=(step%cycle).toInt()
                    for(row in 0 until grid.rows){
                        val distance=head-row
                        val trail=if(distance in 0 until length)1f-distance.toFloat()/length else 0f
                        val green=(if(trail>0f)65+190*trail else 19f).toInt()*level/100
                        val red=if(distance==0)green*3/4 else green/14
                        val blue=if(distance==0)green*3/4 else green/5
                        val i=col*grid.rows+row
                        assertEquals(0xff000000.toInt() or (red shl 16) or (green shl 8) or blue,frame.colors[i])
                        assertEquals(MatrixFrame.ALPHABET[hash(seed xor (row*7919) xor ((if(trail>0f)step.toInt()/3 else tick/12)*31337))%MatrixFrame.ALPHABET.length],frame.glyphs[i])
                    }
                }
            }
        }
    }
    @Test fun incrementalMatrixMatchesFullFormulaAcrossAdjacentAndReversedTicks(){
        fun hash(x:Int):Int{
            var v=x;v=(v xor (v ushr 16))*0x45d9f3b;v=(v xor (v ushr 16))*0x45d9f3b
            return (v xor (v ushr 16)) and Int.MAX_VALUE
        }
        for(grid in listOf(MatrixGrid.fit(1080,2400),MatrixGrid.fit(2400,1080),MatrixGrid.fit(1,1),SceneGrid(64,64).fit(1000,1000))){
            val incremental=MatrixFrame(grid)
            val ticks=(0..35).toList()+listOf(35,12,11,0,999999,Int.MAX_VALUE,0,1,2,12)
            for((index,tick) in ticks.withIndex()){
                val level=if(index%13==0)0 else if(index%9==0)50 else 100
                incremental.update(tick,level)
                val fresh=MatrixFrame(grid)
                fresh.update(tick,level)
                assertArrayEquals(fresh.glyphs,incremental.glyphs)
                assertArrayEquals(fresh.colors,incremental.colors)
                for(col in 0 until grid.columns){
                    val seed=hash(col+127);val length=4+seed%maxOf(1,grid.rows/2)
                    val cycle=grid.rows+length+4+seed%11
                    val step=tick.toLong()*(1+seed%3)/2+seed%cycle
                    val head=(step%cycle).toInt()
                    for(row in 0 until grid.rows){
                        val distance=head-row
                        val inTrail=distance in 0 until length
                        val epoch=if(inTrail)step.toInt()/3 else tick/12
                        assertEquals(MatrixFrame.ALPHABET[hash(seed xor (row*7919) xor (epoch*31337))%MatrixFrame.ALPHABET.length],incremental.glyphs[col*grid.rows+row])
                    }
                }
            }
        }
    }
    @Test fun adjacentTicksAvoidFullGlyphAndColorWrites(){
        val frame=MatrixFrame(MatrixGrid.fit(1080,2400))
        val cells=frame.glyphs.size
        assertTrue(frame.update(0,100))
        assertEquals(cells,frame.glyphWrites);assertEquals(cells,frame.colorWrites)
        assertFalse(frame.update(0,100))
        assertEquals(0,frame.glyphWrites);assertEquals(0,frame.colorWrites)
        assertTrue(frame.update(1,100))
        assertTrue(frame.glyphWrites<cells);assertTrue(frame.colorWrites<cells)
        assertTrue(frame.update(1,50))
        assertEquals(0,frame.glyphWrites);assertEquals(cells,frame.colorWrites)
        assertTrue(frame.update(2,50))
        assertTrue(frame.glyphWrites<cells);assertTrue(frame.colorWrites<cells)
    }
    @Test fun matrixAndDataFieldsParseAndBoundsAreEnforced(){
        val scene=WallpaperDsl.parse(WallpaperDsl.MATRIX_EXAMPLE)
        assertTrue(scene.matrix&&scene.animated)
        assertEquals(4,scene.values.size)
        assertTrue(SceneValueSource.NOTIFICATIONS in scene.dataSources)
        val prefix="DPW 1\nbackground #000000 #000000\n"
        assertFalse(WallpaperDsl.parse(prefix+"value time 0 0 1 .1 #ffffff").animated)
        for(bad in listOf("matrix\nmatrix","value url 0 0 1 .1 #ffffff","value time .8 0 .4 .1 #ffffff","value notifications 0 0 1 .5 #ffffff 9","value battery 0 0 1 .1 #ffffff 2","value time 0 0 1 .1 #ffffff\nmatrix"))
            assertTrue(bad,runCatching{WallpaperDsl.parse(prefix+bad)}.isFailure)
        assertTrue(runCatching{WallpaperDsl.parse(prefix+"value time 0 0 1 .1 #ffffff\n".repeat(9))}.isFailure)
    }
    @Test fun styledFieldsAndOptionalGridAreBounded(){
        val prefix="DPW 1\nbackground #000000 #000000\n"
        val scene=WallpaperDsl.parse(prefix+"grid 10 20\nmatrix 20 40\nsnap value time .19 .11 .6 .2 #ffffff size=.08 align=center font=sans weight=bold format=\"hh:mm a\" template=\"Time: {value}\"\nvalue text 0 .4 .8 .1 #ffffff template=\"Hello world\"")
        assertEquals(SceneGrid(20,40),scene.matrixGrid)
        assertEquals(.2f,scene.values[0].x,.001f);assertEquals(.1f,scene.values[0].y,.001f)
        assertEquals(setOf(SceneValueSource.TIME),scene.dataSources)
        assertEquals("Time: 03:04 PM",scene.values[0].style.render(SceneValueSource.TIME,"15:04",0,emptySet(),java.util.Locale.US))
        assertEquals("Hello world",scene.values[1].style.render(SceneValueSource.TEXT,"",0,emptySet(),java.util.Locale.US))
        val format=SceneTextStyle(format="number",template="Battery {value}%")
        assertEquals("Battery 75%",format.render(SceneValueSource.BATTERY,"75%",0,emptySet(),java.util.Locale.US))
        for(bad in listOf("grid 80 120","matrix 0 5","snap value time 0 0 .5 .1 #ffffff","value time 0 0 1 .1 #ffffff size=.9","value date 0 0 1 .1 #ffffff format=HH:mm","value time 0 0 1 .1 #ffffff format=ss","value text 0 0 1 .1 #ffffff","value time 0 0 1 .1 #ffffff align=center align=left","value time 0 0 1 .1 #ffffff template=\"unterminated"))
            assertTrue(bad,runCatching{WallpaperDsl.parse(prefix+bad)}.isFailure)
    }
    @Test fun privateDataRequiresEveryGate(){
        assertTrue(WallpaperDataPolicy.privateAllowed(true,true,true,false))
        assertFalse(WallpaperDataPolicy.privateAllowed(false,true,true,false))
        assertFalse(WallpaperDataPolicy.privateAllowed(true,false,true,false))
        assertFalse(WallpaperDataPolicy.privateAllowed(true,true,false,false))
        assertFalse(WallpaperDataPolicy.privateAllowed(true,true,true,true))
        assertEquals("abcd",WallpaperDataPolicy.safeText("ab\n\u202ecd"))
    }
}
