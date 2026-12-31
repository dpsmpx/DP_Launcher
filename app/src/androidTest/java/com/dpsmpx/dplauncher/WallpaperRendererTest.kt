// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
@RunWith(AndroidJUnit4::class)
class WallpaperRendererTest{
    @Test fun resumeWithoutNotificationListenerClearsBothProjections(){
        val inst=InstrumentationRegistry.getInstrumentation()
        org.junit.Assume.assumeTrue("Disposable emulator only",
            InstrumentationRegistry.getArguments().getString("dpDisposable")=="true")
        val context=inst.targetContext
        // The ordinary QA emulator has no notification listener grant.
        assertFalse(NotificationBadges.allowed(context))
        inst.runOnMainSync{
            try{
                NotificationBadges.replace(mapOf("app:qa.fixture" to 4))
                WallpaperNotificationData.replace(WallpaperNotificationData.Snapshot(4,listOf("QA fixture")))
                assertEquals(4,NotificationBadges.count("app:qa.fixture"))
                assertNotNull(WallpaperNotificationData.snapshot)
                NotificationBadges.refresh()
                assertEquals(0,NotificationBadges.count("app:qa.fixture"))
                assertNull(WallpaperNotificationData.snapshot)
            }finally{
                NotificationBadges.replace(emptyMap())
                WallpaperNotificationData.replace(null)
            }
        }
    }
    @Test fun rendererReleasesInactiveModesAndRebuildsIdenticalFrames(){
        val renderer=DpWallpaperRenderer()
        val first=Bitmap.createBitmap(120,200,Bitmap.Config.ARGB_8888)
        val second=Bitmap.createBitmap(120,200,Bitmap.Config.ARGB_8888)
        try{
            val matrix=WallpaperConfig(preset=WallpaperPreset.MATRIX,intensity=100)
            val preset=WallpaperConfig(preset=WallpaperPreset.AURORA,intensity=100)
            val scene=WallpaperDsl.parse("DPW 1\nbackground #000000 #000000\nvalue text 0 0 1 .2 #ffffff template=TEST")
            renderer.draw(Canvas(first),matrix,12345)
            assertTrue(renderer.retainedMatrixCells()>0)
            assertEquals(0,renderer.retainedGradients())
            renderer.releaseResources()
            assertEquals(0,renderer.retainedMatrixCells())
            assertEquals(0,renderer.retainedGradients())
            renderer.draw(Canvas(second),matrix,12345)
            assertTrue(first.sameAs(second))
            renderer.draw(Canvas(second),preset,12345)
            assertEquals(0,renderer.retainedMatrixCells())
            assertEquals(1,renderer.retainedGradients())
            renderer.draw(Canvas(second),preset,12345,scene)
            assertEquals(1,renderer.retainedGradients())
            assertTrue(renderer.retainedFonts()>0)
            assertTrue(renderer.cachedTextLayouts()>0)
            renderer.draw(Canvas(second),WallpaperConfig(solidColor=android.graphics.Color.BLACK),0,scene)
            assertEquals(0,renderer.retainedGradients())
            assertEquals(0,renderer.retainedFonts())
            assertEquals(0,renderer.cachedTextLayouts())
            renderer.draw(Canvas(second),matrix,12345)
            assertTrue(first.sameAs(second))
            renderer.draw(Canvas(second),matrix.copy(intensity=0),12345)
            assertEquals(0,renderer.retainedMatrixCells())
            renderer.releaseResources();renderer.releaseResources()
            assertEquals(0,renderer.retainedGradients())
        }finally{first.recycle();second.recycle()}
    }
    @Test fun videoOverlayKeepsUnderlyingPixelsAndDrawsScript(){
        val bitmap=Bitmap.createBitmap(120,200,Bitmap.Config.ARGB_8888)
        val base=android.graphics.Color.rgb(200,20,30)
        try{
            val renderer=DpWallpaperRenderer()
            val scene=WallpaperDsl.parse("DPW 1\nbackground #000000 #000000\nrect .5 .5 .2 .2 #ffffff")
            bitmap.eraseColor(base)
            renderer.draw(Canvas(bitmap),WallpaperConfig(intensity=100),0L,scene,overlay=true)
            assertEquals(base,bitmap.getPixel(0,0))
            assertEquals(android.graphics.Color.WHITE,bitmap.getPixel(60,100))
            bitmap.eraseColor(base)
            renderer.draw(Canvas(bitmap),WallpaperConfig(intensity=0),0L,WallpaperDsl.parse(WallpaperDsl.MATRIX_EXAMPLE),overlay=true)
            assertEquals(base,bitmap.getPixel(0,0))
            renderer.draw(Canvas(bitmap),WallpaperConfig(intensity=0),0L,WallpaperDsl.parse(WallpaperDsl.MATRIX_EXAMPLE))
            assertEquals(android.graphics.Color.BLACK,bitmap.getPixel(0,0))
        }finally{bitmap.recycle()}
    }
    @Test fun wallpaperPreferenceSignalsCoalesceAndStopCleanly(){
        val inst=InstrumentationRegistry.getInstrumentation()
        val context=inst.targetContext
        val prefs=DpWallpaperSettings.prefs(context)
        val key1="dpWallpaperQaSignalA"
        val key2="dpWallpaperQaSignalB"
        var callbacks=0
        val signals=WallpaperSignals(context){callbacks++}
        try{
            inst.runOnMainSync{
                signals.start()
                prefs.edit().putString(key1,"one").putString(key2,"two").apply()
                prefs.edit().putString(key1,"three").apply()
                assertEquals(0,callbacks)
            }
            inst.waitForIdleSync()
            inst.runOnMainSync{
                assertEquals(1,callbacks)
                prefs.edit().putString(key2,"four").apply()
                signals.stop()
            }
            inst.waitForIdleSync()
            inst.runOnMainSync{
                assertEquals(1,callbacks)
                prefs.edit().putString(key1,"five").apply()
            }
            inst.waitForIdleSync()
            inst.runOnMainSync{assertEquals(1,callbacks)}
        }finally{
            inst.runOnMainSync{signals.stop();prefs.edit().remove(key1).remove(key2).apply()}
        }
    }
    @Test fun everyPresetAndPaletteRendersOpaqueFrame(){
        val bitmap=Bitmap.createBitmap(120,200,Bitmap.Config.ARGB_8888)
        try{
            val canvas=Canvas(bitmap);val renderer=DpWallpaperRenderer()
            for(preset in WallpaperPreset.values())for(palette in WallpaperPalette.values()){
                bitmap.eraseColor(0)
                renderer.draw(canvas,WallpaperConfig(preset,palette),12345L)
                assertEquals(255,android.graphics.Color.alpha(bitmap.getPixel(0,0)))
                assertEquals(255,android.graphics.Color.alpha(bitmap.getPixel(119,199)))
            }
        }finally{bitmap.recycle()}
    }
    @Test fun scriptedContoursRespectTimeOverlayPaletteAndLayerOrder(){
        val first=Bitmap.createBitmap(200,100,Bitmap.Config.ARGB_8888)
        val second=Bitmap.createBitmap(200,100,Bitmap.Config.ARGB_8888)
        val renderer=DpWallpaperRenderer()
        try{
            val config=WallpaperConfig(preset=WallpaperPreset.ISOLINES,intensity=100)
            renderer.draw(Canvas(first),config,0)
            renderer.draw(Canvas(second),config.copy(still=true),5000)
            assertTrue(first.sameAs(second))
            renderer.draw(Canvas(second),config,5000)
            assertFalse(first.sameAs(second))
            val scene=WallpaperDsl.parse("""DPW 1
background #000000 #000000
contour y-.5 width=.05 colors=#FF0000,#0000FF
circle .5 .5 .1 #00FF00""")
            first.eraseColor(0)
            renderer.draw(Canvas(first),config,0,scene,overlay=true)
            assertEquals(0,first.getPixel(0,0))
            assertTrue(android.graphics.Color.red(first.getPixel(10,50))>200)
            assertTrue(android.graphics.Color.blue(first.getPixel(190,50))>200)
            assertEquals(android.graphics.Color.GREEN,first.getPixel(100,50))
            second.eraseColor(0)
            renderer.draw(Canvas(second),config.copy(intensity=0),0,scene,overlay=true)
            assertEquals(0,second.getPixel(10,50))
        }finally{
            renderer.releaseResources()
            first.recycle();second.recycle()
        }
    }
    @Test fun customSceneRendersAndBackupValidates(){
        val bitmap=Bitmap.createBitmap(100,100,Bitmap.Config.ARGB_8888)
        try{
            val scene=WallpaperDsl.parse("DPW 1\nbackground #000000 #000000\ncircle .5 .5 .2 #ffffff")
            DpWallpaperRenderer().draw(Canvas(bitmap),WallpaperConfig(intensity=100),0L,scene)
            assertEquals(android.graphics.Color.WHITE,bitmap.getPixel(50,50))
            assertEquals(android.graphics.Color.BLACK,bitmap.getPixel(0,0))
        }finally{bitmap.recycle()}
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val documents=BackupDocuments(context,WorkspaceStore(context))
        val values=mapOf("dpWallpaperDsl" to WallpaperDsl.EXAMPLE)
        assertEquals(values,documents.decode(documents.encodeSettings(Workspace(),values)).settings)
        assertTrue(runCatching{documents.decode(documents.encodeSettings(Workspace(),mapOf("dpWallpaperDsl" to "exec shell")))}.isFailure)
    }
    @Test fun solidColorOverridesSceneAndRoundtrips(){
        val bitmap=Bitmap.createBitmap(32,32,Bitmap.Config.ARGB_8888)
        try{
            val renderer=DpWallpaperRenderer();val scene=WallpaperDsl.parse(WallpaperDsl.EXAMPLE)
            for(value in SolidWallpaper.defaults){
                val color=SolidWallpaper.parse(value)
                renderer.draw(Canvas(bitmap),WallpaperConfig(solidColor=color),123456L,scene)
                assertEquals(color,bitmap.getPixel(0,0));assertEquals(color,bitmap.getPixel(16,16));assertEquals(color,bitmap.getPixel(31,31))
            }
        }finally{bitmap.recycle()}
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val documents=BackupDocuments(context,WorkspaceStore(context))
        val values=mapOf("dpWallpaperInside" to true,"dpWallpaperSolid" to "#FEDCBA","dpWallpaperDsl" to WallpaperDsl.EXAMPLE)
        assertEquals(values,documents.decode(documents.encodeSettings(Workspace(),values)).settings)
        assertTrue(runCatching{documents.decode(documents.encodeSettings(Workspace(),mapOf("dpWallpaperSolid" to "#00112233")))}.isFailure)
    }
    @Test fun particlesMoveAndStaticFrameIsStable(){
        val bitmap=Bitmap.createBitmap(100,100,Bitmap.Config.ARGB_8888)
        try{
            val canvas=Canvas(bitmap);val renderer=DpWallpaperRenderer()
            val scene=WallpaperDsl.parse("DPW 1\nbackground #000000 #000000\nparticles 1 .5 .5 .04 #ffffff .25 .25 4")
            val config=WallpaperConfig(intensity=100)
            renderer.draw(canvas,config,0L,scene)
            assertEquals(android.graphics.Color.WHITE,bitmap.getPixel(50,75))
            renderer.draw(canvas,config,1000L,scene)
            assertEquals(android.graphics.Color.WHITE,bitmap.getPixel(75,50))
            assertEquals(android.graphics.Color.BLACK,bitmap.getPixel(50,75))
            renderer.draw(canvas,config.copy(still=true),1000L,scene)
            assertEquals(android.graphics.Color.WHITE,bitmap.getPixel(50,75))
            assertEquals(android.graphics.Color.BLACK,bitmap.getPixel(75,50))
        }finally{bitmap.recycle()}
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val documents=BackupDocuments(context,WorkspaceStore(context))
        val values=mapOf("dpWallpaperDsl" to WallpaperDsl.PARTICLE_EXAMPLE)
        assertEquals(values,documents.decode(documents.encodeSettings(Workspace(),values)).settings)
    }
    @Test fun gifDecoderRendersBothFramesAndStaticMode(){
        val bytes=android.util.Base64.decode("R0lGODlhBAAEAIEAAP8AAAAAAAAAAAAAACH/C05FVFNDQVBFMi4wAwEAAAAh+QQAFAAAACwAAAAABAAEAAAICQABCBxIsCCAgAAh+QQBFAABACwAAAAABAAEAIEAAP8AAAAAAAAAAAAICQABCBxIsCCAgAA7",android.util.Base64.DEFAULT)
        val frame=GifFrame.decode(bytes)
        assertTrue(frame.animated)
        val bitmap=Bitmap.createBitmap(40,40,Bitmap.Config.ARGB_8888)
        try{
            val canvas=Canvas(bitmap);val c=WallpaperConfig()
            frame.draw(canvas,c,0L)
            assertEquals(android.graphics.Color.RED,bitmap.getPixel(20,20))
            frame.draw(canvas,c,250L)
            assertEquals(android.graphics.Color.BLUE,bitmap.getPixel(20,20))
            frame.draw(canvas,c.copy(still=true),250L)
            assertEquals(android.graphics.Color.RED,bitmap.getPixel(20,20))
        }finally{bitmap.recycle()}
    }
    @Test fun localImagePrimitiveRendersAndMissingSlotIsSafe(){
        val source=Bitmap.createBitmap(8,8,Bitmap.Config.ARGB_8888)
        val target=Bitmap.createBitmap(40,40,Bitmap.Config.ARGB_8888)
        val output=java.io.ByteArrayOutputStream()
        source.eraseColor(android.graphics.Color.RED)
        assertTrue(source.compress(Bitmap.CompressFormat.PNG,100,output))
        val decoded=DslImageStore.decode(output.toByteArray())
        try{
            val scene=WallpaperDsl.parse("DPW 1\nbackground #000000 #000000\nimage 1 .5 .5 .5 .5 1")
            val renderer=DpWallpaperRenderer();val config=WallpaperConfig(intensity=100)
            renderer.draw(Canvas(target),config,0L,scene,mapOf(1 to decoded))
            assertEquals(android.graphics.Color.RED,target.getPixel(20,20))
            assertEquals(android.graphics.Color.BLACK,target.getPixel(0,0))
            renderer.draw(Canvas(target),config,0L,scene)
            assertEquals(android.graphics.Color.BLACK,target.getPixel(20,20))
            val context=InstrumentationRegistry.getInstrumentation().targetContext
            val docs=BackupDocuments(context,WorkspaceStore(context))
            val values=mapOf("dpWallpaperDsl" to "DPW 1\nbackground #000000 #000000\nimage 1 .5 .5 .5 .5 1")
            assertEquals(values,docs.decode(docs.encodeSettings(Workspace(),values)).settings)
        }finally{source.recycle();target.recycle();decoded.recycle()}
        assertTrue(runCatching{DslImageStore.decode(ByteArray(16))}.isFailure)
        assertTrue(runCatching{DslImageStore.read(ByteArray(DslImageStore.MAX_BYTES+1).inputStream())}.isFailure)
    }
    @Test fun customMathMotionMovesPixelsAndRoundtrips(){
        val raw="DPW 1\nbackground #000000 #000000\ncircle calc(1/2) .5 .05 #ffffff .25 0 4 expr(sin(p))"
        val scene=WallpaperDsl.parse(raw)
        val bitmap=Bitmap.createBitmap(100,100,Bitmap.Config.ARGB_8888)
        try{
            val renderer=DpWallpaperRenderer();val config=WallpaperConfig(intensity=100)
            renderer.draw(Canvas(bitmap),config,1000L,scene)
            assertEquals(android.graphics.Color.WHITE,bitmap.getPixel(75,50))
            renderer.draw(Canvas(bitmap),config.copy(still=true),1000L,scene)
            assertEquals(android.graphics.Color.WHITE,bitmap.getPixel(50,50))
            assertEquals(android.graphics.Color.BLACK,bitmap.getPixel(75,50))
        }finally{bitmap.recycle()}
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val docs=BackupDocuments(context,WorkspaceStore(context))
        val values=mapOf("dpWallpaperDsl" to raw)
        assertEquals(values,docs.decode(docs.encodeSettings(Workspace(),values)).settings)
    }
    @Test fun matrixFramesChangeAndStaticFrameIsStable(){
        val bitmap=Bitmap.createBitmap(271,503,Bitmap.Config.ARGB_8888)
        val first=IntArray(bitmap.width*bitmap.height)
        val next=first.copyOf()
        try{
            val renderer=DpWallpaperRenderer();val config=WallpaperConfig(preset=WallpaperPreset.MATRIX,intensity=100)
            renderer.draw(Canvas(bitmap),config,0L)
            bitmap.getPixels(first,0,bitmap.width,0,0,bitmap.width,bitmap.height)
            assertTrue(first.any{it!=android.graphics.Color.BLACK})
            assertTrue(first.all{android.graphics.Color.alpha(it)==255})
            renderer.draw(Canvas(bitmap),config,1200L)
            bitmap.getPixels(next,0,bitmap.width,0,0,bitmap.width,bitmap.height)
            assertFalse(first.contentEquals(next))
            renderer.draw(Canvas(bitmap),config.copy(still=true),1200L)
            bitmap.getPixels(next,0,bitmap.width,0,0,bitmap.width,bitmap.height)
            assertArrayEquals(first,next)
        }finally{bitmap.recycle()}
    }
    @Test fun matrixResizingAndRepeatedFrameKeepOpaqueDeterministicPixels(){
        val renderer=DpWallpaperRenderer()
        val config=WallpaperConfig(preset=WallpaperPreset.MATRIX,intensity=100)
        fun pixels(w:Int,h:Int):IntArray{
            val bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            try{
                renderer.draw(Canvas(bitmap),config,12345L)
                return IntArray(w*h).also{bitmap.getPixels(it,0,w,0,0,w,h)}
            }finally{bitmap.recycle()}
        }
        val first=pixels(491,1091)
        assertArrayEquals(first,pixels(491,1091))
        val rotated=pixels(1091,491)
        assertTrue(rotated.all{it ushr 24==255})
        assertTrue(rotated.any{it!=android.graphics.Color.BLACK})
        assertArrayEquals(first,pixels(491,1091))
    }
    @Test fun styledTextAndGridRenderWithoutPrivateData(){
        val scene=WallpaperDsl.parse("DPW 1\nbackground #000000 #000000\ngrid 10 20\nsnap value text .19 .09 .6 .2 #ffffff size=.08 align=center font=sans weight=bold template=\"HELLO WORLD\"\nvalue battery .1 .5 .8 .2 #ffffff size=.06 format=number template=\"BAT {value}%\"")
        val bitmap=Bitmap.createBitmap(240,480,Bitmap.Config.ARGB_8888)
        try{
            val renderer=DpWallpaperRenderer();val config=WallpaperConfig(intensity=100)
            renderer.draw(Canvas(bitmap),config,0,scene)
            var top=false;var bottom=false
            for(y in 0 until 480)for(x in 0 until 240)if(bitmap.getPixel(x,y)!=android.graphics.Color.BLACK){
                if(y<240)top=true else bottom=true
            }
            assertTrue(top);assertFalse(bottom)
            renderer.draw(Canvas(bitmap),config,0,scene,data=mapOf(SceneValueSource.BATTERY to listOf("75%")))
            assertTrue((240 until 336).any{y->(0 until 240).any{x->bitmap.getPixel(x,y)!=android.graphics.Color.BLACK}})
        }finally{bitmap.recycle()}
    }
    @Test fun valueFieldsRenderOnlyWithSuppliedDataAndConsentIsNotPortable(){
        val bitmap=Bitmap.createBitmap(200,100,Bitmap.Config.ARGB_8888)
        val pixels=IntArray(20000)
        val raw="DPW 1\nbackground #000000 #000000\nvalue time .1 .1 .8 .4 #ffffff"
        val scene=WallpaperDsl.parse(raw)
        try{
            val renderer=DpWallpaperRenderer()
            renderer.draw(Canvas(bitmap),WallpaperConfig(),0L,scene)
            bitmap.getPixels(pixels,0,200,0,0,200,100)
            assertTrue(pixels.all{it==android.graphics.Color.BLACK})
            renderer.draw(Canvas(bitmap),WallpaperConfig(),0L,scene,data=mapOf(SceneValueSource.TIME to listOf("12:34")))
            bitmap.getPixels(pixels,0,200,0,0,200,100)
            assertTrue(pixels.any{it!=android.graphics.Color.BLACK})
        }finally{bitmap.recycle()}
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val docs=BackupDocuments(context,WorkspaceStore(context))
        val settings=mapOf("dpWallpaperDsl" to raw,"dpWallpaperPreset" to "MATRIX")
        assertEquals(settings,docs.decode(docs.encodeSettings(Workspace(),settings+mapOf(WallpaperLiveData.CLOCK to true,WallpaperNotificationData.KEY to true))).settings)
    }
    @Test fun conditionalShapesAndValuesFailClosedAndRenderWhenActive(){
        val raw="DPW 1\nbackground #000000 #000000\nwhen low_battery circle .5 .5 .1 #ff0000\nwhen has_notifications value notifications .05 .05 .9 .2 #ffffff 1"
        val scene=WallpaperDsl.parse(raw)
        val bitmap=Bitmap.createBitmap(100,100,Bitmap.Config.ARGB_8888)
        val pixels=IntArray(10000)
        try{
            val renderer=DpWallpaperRenderer();val config=WallpaperConfig(intensity=100)
            val data=mapOf(SceneValueSource.NOTIFICATIONS to listOf("Example"))
            renderer.draw(Canvas(bitmap),config,0L,scene,data=data)
            bitmap.getPixels(pixels,0,100,0,0,100,100)
            assertTrue(pixels.all{it==android.graphics.Color.BLACK})
            renderer.draw(Canvas(bitmap),config,0L,scene,data=data,conditions=setOf(SceneCondition.LOW_BATTERY))
            assertEquals(android.graphics.Color.RED,bitmap.getPixel(50,50))
            renderer.draw(Canvas(bitmap),config,0L,scene,data=data,conditions=setOf(SceneCondition.HAS_NOTIFICATIONS))
            assertEquals(android.graphics.Color.BLACK,bitmap.getPixel(50,50))
            bitmap.getPixels(pixels,0,100,0,0,100,100)
            assertTrue(pixels.any{it!=android.graphics.Color.BLACK})
        }finally{bitmap.recycle()}
    }
    @Test fun publicTextLayoutsReuseAndInvalidateWithoutChangingPixels(){
        val bitmap=Bitmap.createBitmap(240,480,Bitmap.Config.ARGB_8888)
        val resized=Bitmap.createBitmap(480,240,Bitmap.Config.ARGB_8888)
        val renderer=DpWallpaperRenderer()
        val config=WallpaperConfig()
        val scene=WallpaperDsl.parse("DPW 1\nbackground #000000 #000000\nvalue time .1 .1 .8 .2 #ffffff align=center overflow=shrink\nvalue text .1 .4 .8 .2 #ffffff template=STATIC")
        fun pixels(target:Bitmap)=IntArray(target.width*target.height).also{target.getPixels(it,0,target.width,0,0,target.width,target.height)}
        val data=mapOf(SceneValueSource.TIME to listOf("12:34"))
        try{
            renderer.draw(Canvas(bitmap),config,0L,scene,data=data)
            val first=pixels(bitmap)
            assertEquals(2L,renderer.textLayoutBuilds)
            assertEquals(2,renderer.cachedTextLayouts())
            repeat(10){renderer.draw(Canvas(bitmap),config,it.toLong(),scene,data=data.toMap())}
            assertEquals(2L,renderer.textLayoutBuilds)
            assertArrayEquals(first,pixels(bitmap))
            val changed=mapOf(SceneValueSource.TIME to listOf("12:35"))
            renderer.draw(Canvas(bitmap),config,0L,scene,data=changed)
            assertEquals(3L,renderer.textLayoutBuilds)
            assertFalse(first.contentEquals(pixels(bitmap)))
            renderer.draw(Canvas(resized),config,0L,scene,data=changed)
            assertEquals(5L,renderer.textLayoutBuilds)
            renderer.draw(Canvas(resized),config,0L,scene)
            assertEquals(1,renderer.cachedTextLayouts())
            renderer.clearTextLayouts()
            assertEquals(0,renderer.cachedTextLayouts())
            renderer.draw(Canvas(bitmap),config,0L,scene,data=data)
            assertArrayEquals(first,pixels(bitmap))
        }finally{bitmap.recycle();resized.recycle()}
    }
    @Test fun privateTextIsNeverCachedAndAbsentDataRemovesPixels(){
        val bitmap=Bitmap.createBitmap(240,480,Bitmap.Config.ARGB_8888)
        val scene=WallpaperDsl.parse("DPW 1\nbackground #000000 #000000\nvalue notifications .1 .1 .8 .2 #ffffff\nwhen has_notifications value text .1 .4 .8 .2 #ffffff template=PRIVATE")
        val renderer=DpWallpaperRenderer()
        val data=mapOf(SceneValueSource.NOTIFICATIONS to listOf("Example"))
        val conditions=setOf(SceneCondition.HAS_NOTIFICATIONS)
        try{
            repeat(2){renderer.draw(Canvas(bitmap),WallpaperConfig(),0L,scene,data=data,conditions=conditions)}
            assertEquals(0,renderer.cachedTextLayouts())
            assertEquals(4L,renderer.textLayoutBuilds)
            renderer.draw(Canvas(bitmap),WallpaperConfig(),0L,scene)
            val pixels=IntArray(bitmap.width*bitmap.height)
            bitmap.getPixels(pixels,0,bitmap.width,0,0,bitmap.width,bitmap.height)
            assertTrue(pixels.all{it==android.graphics.Color.BLACK})
            assertEquals(0,renderer.cachedTextLayouts())
        }finally{bitmap.recycle()}
    }
    @Test fun publicTextLayoutInvalidatesLocaleAndMutableInput(){
        val bitmap=Bitmap.createBitmap(160,320,Bitmap.Config.ARGB_8888)
        val scene=WallpaperDsl.parse("DPW 1\nbackground #000000 #000000\nvalue date .1 .1 .8 .2 #ffffff format=MMMM")
        val renderer=DpWallpaperRenderer()
        val lines=mutableListOf("2026-01-01")
        val data=mapOf(SceneValueSource.DATE to lines)
        val old=java.util.Locale.getDefault()
        try{
            java.util.Locale.setDefault(java.util.Locale.US)
            renderer.draw(Canvas(bitmap),WallpaperConfig(),0L,scene,data=data)
            assertEquals(1L,renderer.textLayoutBuilds)
            lines[0]="2026-02-01"
            renderer.draw(Canvas(bitmap),WallpaperConfig(),0L,scene,data=data)
            assertEquals(2L,renderer.textLayoutBuilds)
            java.util.Locale.setDefault(java.util.Locale.FRANCE)
            renderer.draw(Canvas(bitmap),WallpaperConfig(),0L,scene,data=data)
            assertEquals(3L,renderer.textLayoutBuilds)
            renderer.draw(Canvas(bitmap),WallpaperConfig(solidColor=android.graphics.Color.BLACK),0L,scene,data=data)
            assertEquals(0,renderer.cachedTextLayouts())
        }finally{java.util.Locale.setDefault(old);bitmap.recycle()}
    }
    @Test fun liveDataConsentChangesInvalidateCachedValuesImmediately(){
        val inst=InstrumentationRegistry.getInstrumentation()
        val ctx=inst.targetContext
        val prefs=DpWallpaperSettings.prefs(ctx)
        inst.runOnMainSync{
            val keys=listOf(WallpaperLiveData.CLOCK,WallpaperLiveData.BATTERY)
            val old=prefs.all.filterKeys{it in keys}
            try{
                val live=WallpaperLiveData(ctx)
                val sources=setOf(SceneValueSource.TIME_SECONDS,SceneValueSource.NEXT_ALARM,SceneValueSource.BATTERY)
                prefs.edit().putBoolean(WallpaperLiveData.CLOCK,true).putBoolean(WallpaperLiveData.BATTERY,true).commit()
                assertTrue(live.enabled(sources,false))
                val first=live.read(sources,false)
                assertTrue(SceneValueSource.TIME_SECONDS in first.values)
                assertTrue(SceneValueSource.NEXT_ALARM in first.values)
                prefs.edit().putBoolean(WallpaperLiveData.CLOCK,false).putBoolean(WallpaperLiveData.BATTERY,false).commit()
                assertFalse(live.enabled(sources,false))
                assertTrue(live.read(sources,false).values.isEmpty())
                assertTrue(live.read(sources,false).conditions.isEmpty())
                prefs.edit().putBoolean(WallpaperLiveData.CLOCK,true).commit()
                val restored=live.read(sources,false)
                assertTrue(SceneValueSource.TIME_SECONDS in restored.values)
                assertFalse(SceneValueSource.BATTERY in restored.values)
                assertTrue(live.read(emptySet(),false).values.isEmpty())
                live.clear()
                assertTrue(SceneValueSource.TIME_SECONDS in live.read(sources,false).values)
            }finally{
                val editor=prefs.edit()
                for(key in keys){
                    val value=old[key]
                    if(value is Boolean)editor.putBoolean(key,value) else editor.remove(key)
                }
                editor.commit()
            }
        }
    }
    @Test fun portableWallpaperSettingsAndBounds(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val documents=BackupDocuments(context,WorkspaceStore(context))
        val values=mapOf("dpWallpaperInside" to true,"dpWallpaperPreset" to "WAVES","dpWallpaperPalette" to "FOREST","dpWallpaperFps" to 20,"dpWallpaperSpeed" to 150,"dpWallpaperIntensity" to 75,"dpWallpaperStill" to false)
        val raw=documents.encodeSettings(Workspace(),values)
        assertEquals(values,documents.decode(raw).settings)
        assertTrue(runCatching{documents.decode(documents.encodeSettings(Workspace(),mapOf("dpWallpaperFps" to 120)))}.isFailure)
    }
}
