// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test
class VideoPolicyTest{
    @Test fun metadataBounds(){
        VideoPolicy.validate(1280,720,60_000_000,30,1800)
        VideoPolicy.validate(720,1280,1_000_000,null,24)
        for(args in listOf(intArrayOf(4097,720,30,30),intArrayOf(4096,4096,30,30),intArrayOf(640,480,61,30),intArrayOf(640,480,30,100)))
            assertTrue(runCatching{VideoPolicy.validate(args[0],args[1],1_000_000,args[2],args[3])}.isFailure)
        assertTrue(runCatching{VideoPolicy.validate(64,64,VideoPolicy.MAX_DURATION_US+1,30,1)}.isFailure)
    }
    @Test fun copyAndLimit(){
        val out=java.io.ByteArrayOutputStream()
        assertEquals(3L,VideoPolicy.copy(byteArrayOf(1,2,3).inputStream(),out))
        assertArrayEquals(byteArrayOf(1,2,3),out.toByteArray())
        val sink=object:java.io.OutputStream(){override fun write(b:Int){};override fun write(b:ByteArray,off:Int,len:Int){}}
        val huge=object:java.io.InputStream(){
            var remaining=VideoPolicy.MAX_BYTES+1
            override fun read():Int=if(remaining-- > 0)0 else -1
            override fun read(b:ByteArray,off:Int,len:Int):Int{
                if(remaining<=0)return -1
                val count=minOf(remaining,len);remaining-=count;return count
            }
        }
        assertTrue(runCatching{VideoPolicy.copy(huge,sink)}.isFailure)
    }
    @Test fun homePlaybackActionsPreserveAllEligibilityGates(){
        val flags=listOf(false,true)
        for(visible in flags)for(ready in flags)for(interactive in flags)for(powerSave in flags)
        for(preview in flags)for(sameSource in flags)for(solid in flags)for(still in flags)
        for(speed in listOf(0,100))for(prepared in flags){
            val oldPlay=(preview||!solid&&sameSource)&&VideoPolicy.playing(visible,ready,interactive,powerSave,!preview&&still,if(preview)100 else speed)
            val oldRetain=!oldPlay&&!preview&&sameSource&&interactive&&!powerSave&&!solid&&!still&&speed>0&&ready&&prepared
            val expected=if(oldPlay)VideoPolicy.HomeAction.PLAY else if(oldRetain)VideoPolicy.HomeAction.RETAIN_PAUSED else VideoPolicy.HomeAction.RELEASE
            assertEquals(expected,VideoPolicy.homeAction(visible,ready,interactive,powerSave,preview,sameSource,solid,still,speed,prepared))
        }
    }
    @Test fun cropStateSkipsOnlyIdenticalValidGeometry(){
        val state=VideoCropState()
        assertNull(state.update(0,200,200,100))
        assertEquals(VideoPolicy.cropScale(100,200,200,100),state.update(100,200,200,100))
        assertNull(state.update(100,200,200,100))
        assertNull(state.update(100,200,0,100))
        assertEquals(VideoPolicy.cropScale(200,100,200,100),state.update(200,100,200,100))
        assertEquals(VideoPolicy.cropScale(200,100,100,200),state.update(200,100,100,200))
        assertNull(state.update(200,100,100,200))
        state.reset()
        assertEquals(VideoPolicy.cropScale(200,100,100,200),state.update(200,100,100,200))
    }
    @Test fun lifecycleAndCrop(){
        assertTrue(VideoPolicy.playing(true,true,true,false,false,100))
        assertFalse(VideoPolicy.playing(false,true,true,false,false,100))
        assertFalse(VideoPolicy.playing(true,false,true,false,false,100))
        assertFalse(VideoPolicy.playing(true,true,false,false,false,100))
        assertFalse(VideoPolicy.playing(true,true,true,true,false,100))
        assertFalse(VideoPolicy.playing(true,true,true,false,true,100))
        assertFalse(VideoPolicy.playing(true,true,true,false,false,0))
        val (x,y)=VideoPolicy.cropScale(100,200,200,100)
        assertEquals(4f,x,.001f);assertEquals(1f,y,.001f)
    }
}
