// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.UpdatePolicy
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReleaseDiscoveryTest{
    private val ctx get()=InstrumentationRegistry.getInstrumentation().targetContext
    private fun url(tag:String,name:String)="https://github.com/${UpdatePolicy.REPO}/releases/download/$tag/$name"
    private fun release(tag:String,pre:Boolean=false,draft:Boolean=false)=JSONObject()
        .put("tag_name",tag).put("draft",draft).put("prerelease",pre)
        .put("assets",JSONArray().put(JSONObject().put("name",UpdatePolicy.APK)
            .put("browser_download_url",url(tag,UpdatePolicy.APK)).put("size",100))
            .put(JSONObject().put("name",UpdatePolicy.META).put("browser_download_url",url(tag,UpdatePolicy.META))))
    private fun metadata(tag:String,code:Int,digest:String="a".repeat(64))=JSONObject()
        .put("schema",1).put("package",ctx.packageName).put("tag",tag)
        .put("versionName",tag.removePrefix("v")).put("versionCode",code)
        .put("apk",UpdatePolicy.APK).put("size",100).put("sha256",digest).toString()
    @Test fun cumulativeBilingualNotesAreOptionalAndBounded(){
        val tag="v0.1.5-dev.68"
        fun row(code:Int,version:String)=JSONObject().put("code",code).put("version",version)
            .put("en",JSONArray().put("English "+code)).put("ru",JSONArray().put("Русский "+code))
        val history=JSONArray().put(row(61,"0.1.4")).put(row(64,"0.1.5-dev.64")).put(row(68,"0.1.5-dev.68"))
        val updates=ReleaseUpdates(ctx)
        fun scan(notes:JSONArray)=updates.scanReleases(listOf(release(tag,true)),true,61){
            JSONObject(metadata(tag,68)).put("history",notes).toString()
        }
        val result=scan(history)
        assertFalse(result.incomplete)
        val candidate=requireNotNull(result.candidate)
        val selected=com.dpsmpx.dplauncher.core.ReleaseHistory.since(candidate.notes,61,68)
        assertEquals(listOf(64L,68L),selected.map{it.code})
        assertEquals(60L,candidate.historyFloor)
        assertEquals(listOf("Русский 64"),selected.first().lines("ru"))
        assertEquals(listOf("English 64"),selected.first().lines("en"))
        val invalid=scan(JSONArray().put(row(68,"0.1.4")))
        assertNotNull(invalid.candidate);assertFalse(invalid.incomplete)
        assertTrue(requireNotNull(invalid.candidate).notes.isEmpty())
        val duplicate=scan(JSONArray().put(row(68,"0.1.5-dev.68")).put(row(68,"0.1.5-dev.68")))
        assertTrue(requireNotNull(duplicate.candidate).notes.isEmpty())
        val legacy=updates.scanReleases(listOf(release(tag,true)),true,61){metadata(tag,68)}
        assertTrue(requireNotNull(legacy.candidate).notes.isEmpty())
    }
    @Test fun failedManifestDoesNotHideOtherVerifiedCandidate(){
        val updates=ReleaseUpdates(ctx)
        val good="v0.1.2-dev.57";val bad="v0.1.2-dev.58"
        val result=updates.scanReleases(listOf(release(bad,true),release(good,true)),true,56){u->
            if(u==url(bad,UpdatePolicy.META))throw java.io.IOException("Unavailable")
            assertEquals(url(good,UpdatePolicy.META),u)
            metadata(good,57)
        }
        assertEquals(57L,result.candidate?.code)
        assertTrue(result.incomplete)
        val none=updates.scanReleases(listOf(release(bad,true)),true,56){throw java.io.IOException("Unavailable")}
        assertNull(none.candidate);assertTrue(none.incomplete)
    }
    @Test fun stableChannelNeverFetchesDraftsOrDevelopmentTags(){
        val stable="v0.1.2"
        val result=ReleaseUpdates(ctx).scanReleases(listOf(release("v0.1.3",true),
            release("v0.1.3-dev.60"),release("v0.1.4",draft=true),release(stable)),false,56){u->
            assertEquals(url(stable,UpdatePolicy.META),u)
            metadata(stable,58)
        }
        assertEquals(stable,result.candidate?.tag);assertFalse(result.incomplete)
    }
    @Test fun highestCodeWinsAndConflictingTopCodeFailsClosed(){
        val a="v0.1.2-dev.57";val b="v0.1.2-dev.58"
        val updates=ReleaseUpdates(ctx)
        val items=listOf(release(a,true),release(b,true))
        val highest=updates.scanReleases(items,true,56){u->
            if(u==url(a,UpdatePolicy.META))metadata(a,57)else metadata(b,58)
        }
        assertEquals(b,highest.candidate?.tag);assertFalse(highest.incomplete)
        val conflict=updates.scanReleases(items,true,56){u->
            if(u==url(a,UpdatePolicy.META))metadata(a,58)else metadata(b,58,"b".repeat(64))
        }
        assertNull(conflict.candidate);assertTrue(conflict.incomplete)
    }
    @Test fun invalidAssetAndMetadataAreNotSuccessfulNoUpdate(){
        val tag="v0.1.2-dev.57"
        val bad=release(tag,true)
        bad.getJSONArray("assets").getJSONObject(1).put("browser_download_url","https://example.com/update.json")
        val updates=ReleaseUpdates(ctx)
        val result=updates.scanReleases(listOf(bad),true,56){error("Untrusted URL must not be fetched")}
        assertNull(result.candidate);assertTrue(result.incomplete)
        val invalid=updates.scanReleases(listOf(release(tag,true)),true,56){"{}"}
        assertNull(invalid.candidate);assertTrue(invalid.incomplete)
        val old=updates.scanReleases(listOf(release(tag,true)),true,57){metadata(tag,57)}
        assertNull(old.candidate);assertFalse(old.incomplete)
    }
    @Test fun duplicateAssetsAndInterruptedReadAreRejected(){
        val tag="v0.1.2-dev.57"
        val bad=release(tag,true)
        bad.getJSONArray("assets").put(bad.getJSONArray("assets").getJSONObject(1))
        val updates=ReleaseUpdates(ctx)
        val result=updates.scanReleases(listOf(bad),true,56){error("Duplicate asset must not be fetched")}
        assertTrue(result.incomplete);assertNull(result.candidate)
        try{
            updates.scanReleases(listOf(release(tag,true)),true,56){throw InterruptedException()}
            fail("Cancellation must propagate")
        }catch(expected:InterruptedException){}
    }
}
