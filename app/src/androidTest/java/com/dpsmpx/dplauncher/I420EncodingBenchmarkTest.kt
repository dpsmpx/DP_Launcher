// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dpsmpx.dplauncher.core.ShortVideoPolicy
import com.dpsmpx.dplauncher.core.I420InputWriter
import java.nio.ByteBuffer
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

private fun referenceI420(pixels:IntArray,w:Int,h:Int,target:ByteArray){
    val area=w*h
    for(i in pixels.indices){
        val p=pixels[i];val r=p ushr 16 and 255;val g=p ushr 8 and 255;val b=p and 255
        target[i]=(((66*r+129*g+25*b+128) shr 8)+16).coerceIn(16,235).toByte()
    }
    for(y in 0 until h step 2)for(x in 0 until w step 2){
        var r=0;var g=0;var b=0
        for(dy in 0..1)for(dx in 0..1){
            val p=pixels[(y+dy)*w+x+dx]
            r+=p ushr 16 and 255;g+=p ushr 8 and 255;b+=p and 255
        }
        r=(r+2)/4;g=(g+2)/4;b=(b+2)/4
        val i=y/2*(w/2)+x/2
        target[area+i]=(((-38*r-74*g+112*b+128) shr 8)+128).coerceIn(16,240).toByte()
        target[area+area/4+i]=(((112*r-94*g-18*b+128) shr 8)+128).coerceIn(16,240).toByte()
    }
}

@RunWith(AndroidJUnit4::class)
class I420EncodingBenchmarkTest{
    @Test fun compareFusedAndReferenceEncodingPreparation(){
        val w=1280;val h=720;val area=w*h
        val random=java.util.Random(192)
        val pixels=IntArray(area){random.nextInt()}
        val reference=ByteArray(area*3/2)
        val actual=reference.clone()
        val writer=I420InputWriter(w,h)
        val direct=ByteBuffer.allocateDirect(actual.size)
        val packed=ByteBuffer.allocateDirect(actual.size)
        fun baseline(){referenceI420(pixels,w,h,reference)}
        fun fused(){ShortVideoPolicy.rgbToI420(pixels,w,h,actual)}
        fun oldPack(){
            direct.clear();direct.put(reference,0,area)
            for(i in 0 until area/4){direct.put(reference[area+i]);direct.put(reference[area+area/4+i])}
        }
        fun newPack(){packed.clear();writer.packed(actual,packed,false)}
        fun measure(mode:String,pass:Int,operation:()->Unit){
            val started=SystemClock.elapsedRealtimeNanos()
            val cpu=SystemClock.currentThreadTimeMillis()
            operation()
            Log.i("DPMediaQA","DP_I420_PREP mode=$mode pass=$pass pixels=$area wall_ns=${SystemClock.elapsedRealtimeNanos()-started} thread_cpu_ms=${SystemClock.currentThreadTimeMillis()-cpu}")
        }
        fun equal(){
            assertArrayEquals(reference,actual)
            assertEquals(actual.size,direct.position());assertEquals(actual.size,packed.position())
            for(i in actual.indices)assertEquals(direct.get(i),packed.get(i))
        }
        baseline();fused();oldPack();newPack();equal()
        repeat(3){pass->
            if(pass%2==0){
                measure("reference",pass,::baseline);measure("fused",pass,::fused)
                measure("pack_direct",pass,::oldPack);measure("pack_bulk",pass,::newPack)
            }else{
                measure("fused",pass,::fused);measure("reference",pass,::baseline)
                measure("pack_bulk",pass,::newPack);measure("pack_direct",pass,::oldPack)
            }
            equal()
        }
        Log.i("DPMediaQA","DP_I420_PREP_PASS pixels=$area passes=3 exact=true")
    }
}
