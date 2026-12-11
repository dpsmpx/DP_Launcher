// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.res.AssetManager
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.VerifiedCategoryCopy
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Descriptive I/O evidence, not a latency gate. Disposable QA only. */
@RunWith(AndroidJUnit4::class)
class CategoryIoTrialTest{
    @Test fun compareVerifiedStreamingBuffers(){
        val args=InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("dpDisposable")=="true"&&args.getString("dpCategoryIoTrials")=="true")
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val manifest=ctx.assets.open("category_manifest.json").use(OfflineCategories::parseManifest)
        val buffers=listOf(32768,131072,524288)
        for(round in 1..2){
            for(buffer in if(round==1)buffers else buffers.reversed()){
                val tmp=File.createTempFile("category-io-qa-",".tmp",ctx.cacheDir)
                try{
                    val start=SystemClock.elapsedRealtime()
                    var copy=0L;var cpu=0L;var sync=0L;var reads=0L
                    ctx.assets.open("dp_app_categories.sqlite",AssetManager.ACCESS_STREAMING).use{input->
                        tmp.outputStream().use{output->
                            val cpuStart=SystemClock.currentThreadTimeMillis()
                            reads=VerifiedCategoryCopy.copy(input,output,manifest.bytes,manifest.digest,buffer)
                            cpu=SystemClock.currentThreadTimeMillis()-cpuStart
                            copy=SystemClock.elapsedRealtime()-start
                            val syncStart=SystemClock.elapsedRealtime()
                            output.fd.sync()
                            sync=SystemClock.elapsedRealtime()-syncStart
                        }
                    }
                    assertEquals(manifest.bytes,tmp.length())
                    assertTrue(reads>0)
                    android.util.Log.i("DPCategoryIO","DP_CATEGORY_IO round=$round buffer=$buffer bytes=${manifest.bytes} copy_ms=$copy cpu_ms=$cpu sync_ms=$sync reads=$reads sha256=${manifest.digest}")
                }finally{assertTrue("Temporary benchmark file must be removed",tmp.delete()||!tmp.exists())}
            }
        }
    }
}
