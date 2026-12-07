// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
@RunWith(AndroidJUnit4::class)
class VideoWallpaperTest{
    private fun fixture():ByteArray{
        // Original synthetic red 64x64, 10 fps, 0.5s, no audio.
        return android.util.Base64.decode("AAAAIGZ0eXBpc29tAAACAGlzb21pc28yYXZjMW1wNDEAAAN1bW9vdgAAAGxtdmhkAAAAAAAAAAAAAAAAAAAD6AAAAfQAAQAAAQAAAAAAAAAAAAAAAAEAAAAAAAAAAAAAAAAAAAABAAAAAAAAAAAAAAAAAABAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAgAAAqB0cmFrAAAAXHRraGQAAAADAAAAAAAAAAAAAAABAAAAAAAAAfQAAAAAAAAAAAAAAAAAAAAAAAEAAAAAAAAAAAAAAAAAAAABAAAAAAAAAAAAAAAAAABAAAAAAEAAAABAAAAAAAAkZWR0cwAAABxlbHN0AAAAAAAAAAEAAAH0AAAIAAABAAAAAAIYbWRpYQAAACBtZGhkAAAAAAAAAAAAAAAAAAAoAAAAFABVxAAAAAAALWhkbHIAAAAAAAAAAHZpZGUAAAAAAAAAAAAAAABWaWRlb0hhbmRsZXIAAAABw21pbmYAAAAUdm1oZAAAAAEAAAAAAAAAAAAAACRkaW5mAAAAHGRyZWYAAAAAAAAAAQAAAAx1cmwgAAAAAQAAAYNzdGJsAAAAv3N0c2QAAAAAAAAAAQAAAK9hdmMxAAAAAAAAAAEAAAAAAAAAAAAAAAAAAAAAAEAAQABIAAAASAAAAAAAAAABFUxhdmM2MS4xOS4xMDEgbGlieDI2NAAAAAAAAAAAAAAAGP//AAAANWF2Y0MBZAAK/+EAGGdkAAqs2UQmwEQAAAMABAAAAwBQPEiWWAEABmjr48siwP34+AAAAAAQcGFzcAAAAAEAAAABAAAAFGJ0cnQAAAAAAAAw8AAABdAAAAAYc3R0cwAAAAAAAAABAAAABQAABAAAAAAUc3RzcwAAAAAAAAABAAAAAQAAADhjdHRzAAAAAAAAAAUAAAABAAAIAAAAAAEAABQAAAAAAQAACAAAAAABAAAAAAAAAAEAAAQAAAAAHHN0c2MAAAAAAAAAAQAAAAEAAAAFAAAAAQAAAChzdHN6AAAAAAAAAAAAAAAFAAAAKwAAAA4AAAAMAAAADAAAAAwAAAAUc3RjbwAAAAAAAAABAAADpQAAAGF1ZHRhAAAAWW1ldGEAAAAAAAAAIWhkbHIAAAAAAAAAAG1kaXJhcHBsAAAAAAAAAAAAAAAALGlsc3QAAAAkqXRvbwAAABxkYXRhAAAAAQAAAABMYXZmNjEuNy4xMDMAAAAIZnJlZQAAAGVtZGF0AAAAJ2WIhAAQ//7mwPmWVQ1Xf/1pPSv4zSLlJeKSOrCiJeV3ezaG+F4beQAAAApBmiRsQ3/+p4+IAAAACEGeQniHfwW9AAAACAGeYXRDfwd8AAAACAGeY2pDfwd9",android.util.Base64.DEFAULT)
    }
    @Test fun nativeExtractorValidatesLocalAvc(){
        val bytes=fixture()
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val (id,info)=VideoWallpaperStore.stage(context,bytes.inputStream())
        try{
            assertEquals(64,info.width);assertEquals(64,info.height);assertEquals(5,info.samples)
            assertTrue(info.durationUs in 400000L..600000L)
            assertEquals(info,VideoWallpaperStore.inspect(VideoWallpaperStore.file(context,id)))
        }finally{VideoWallpaperStore.delete(context,id)}
        assertTrue(runCatching{VideoWallpaperStore.stage(context,ByteArray(32).inputStream())}.isFailure)
    }
    @Test fun systemPlayerReleasesBorrowedSurfaceAndRejectsIneligibleStart(){
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val context=instrumentation.targetContext
        val (id,_)=VideoWallpaperStore.stage(context,fixture().inputStream())
        try{
            instrumentation.runOnMainSync{
                val texture=android.graphics.SurfaceTexture(false)
                val surface=android.view.Surface(texture)
                var allowed=false
                var failures=0
                val player=SystemVideoPlayer({allowed},failure={failures++})
                try{
                    player.start(VideoWallpaperStore.file(context,id),surface)
                    assertFalse(player.active);assertEquals(1,failures)
                    allowed=true
                    player.start(VideoWallpaperStore.file(context,id),surface)
                    assertTrue(player.active)
                    player.stop();player.stop()
                    assertFalse(player.active)
                    assertTrue(surface.isValid)
                }finally{player.stop();surface.release();texture.release()}
            }
        }finally{VideoWallpaperStore.delete(context,id)}
    }
}
