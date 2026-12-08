// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test
class UpdatePolicyTest{
    @Test fun exactAsset(){
        val url="https://github.com/dpsmpx/DP_Launcher/releases/download/v0.1.0-dev.11/dp-launcher.apk"
        assertTrue(UpdatePolicy.validAsset(url,"v0.1.0-dev.11",UpdatePolicy.APK))
        assertFalse(UpdatePolicy.validAsset(url.replace("github.com","evil.com"),"v0.1.0-dev.11",UpdatePolicy.APK))
        assertFalse(UpdatePolicy.validAsset(url+"?x=1","v0.1.0-dev.11",UpdatePolicy.APK))
    }
    @Test fun redirects(){assertTrue(UpdatePolicy.allowedRedirect("https://release-assets.githubusercontent.com/a?token=x"));assertFalse(UpdatePolicy.allowedRedirect("http://github.com/a"));assertFalse(UpdatePolicy.allowedRedirect("https://github.com.evil.example/a"))}
    @Test fun versionsAndDigest(){assertTrue(UpdatePolicy.newer(11,10));assertFalse(UpdatePolicy.newer(10,10));assertFalse(UpdatePolicy.newer(9,10));assertTrue(UpdatePolicy.validDigest("a".repeat(64)));assertFalse(UpdatePolicy.validDigest("x".repeat(64)))}
    @Test fun candidateAndCacheValidation(){
        val tag="v0.1.1"
        val url="https://github.com/dpsmpx/DP_Launcher/releases/download/$tag/dp-launcher.apk"
        val digest="a".repeat(64)
        assertTrue(UpdatePolicy.validCandidate(tag,"0.1.1",54,100,digest,url,53))
        assertFalse(UpdatePolicy.validCandidate(tag,"0.1.2",54,100,digest,url,53))
        assertFalse(UpdatePolicy.validCandidate(tag,"0.1.1",53,100,digest,url,53))
        assertFalse(UpdatePolicy.validCandidate(tag,"0.1.1",54,0,digest,url,53))
        assertFalse(UpdatePolicy.validCandidate(tag,"0.1.1",54,UpdatePolicy.MAX_APK+1,digest,url,53))
        assertEquals(53L,UpdatePolicy.integer(53))
        assertNull(UpdatePolicy.integer("53"));assertNull(UpdatePolicy.integer(53.5))
        assertTrue(UpdatePolicy.validEtag("W/\"abc\""))
        assertFalse(UpdatePolicy.validEtag("bad\nheader"))
        assertEquals(digest,UpdatePolicy.fileDigest(UpdatePolicy.fileName(digest)))
        assertNull(UpdatePolicy.fileDigest("dp-launcher.apk"))
        assertNull(UpdatePolicy.fileDigest("../"+UpdatePolicy.fileName(digest)))
        assertNotEquals(UpdatePolicy.fileName(digest),UpdatePolicy.fileName("b".repeat(64)))
    }
    @Test fun exactSizeAndContentHash(){
        val bytes="abc".toByteArray()
        val hash="ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
        fun matches(value:ByteArray,size:Long,digest:String=hash)=UpdatePolicy.matches(value.inputStream(),size,digest)
        assertTrue(matches(bytes,3))
        assertFalse(matches(bytes,2));assertFalse(matches(bytes,4))
        assertFalse(matches("abd".toByteArray(),3))
        assertFalse(matches(bytes,3,"x".repeat(64)))
    }
    @Test fun exactSigners(){assertTrue(UpdatePolicy.sameSigners(setOf("a"),setOf("a")));assertFalse(UpdatePolicy.sameSigners(setOf("a"),setOf("b")));assertFalse(UpdatePolicy.sameSigners(emptySet(),emptySet()));assertFalse(UpdatePolicy.sameSigners(setOf("a"),setOf("a","b")))}
}
