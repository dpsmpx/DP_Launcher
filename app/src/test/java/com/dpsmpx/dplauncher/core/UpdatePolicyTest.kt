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
    @Test fun exactSigners(){assertTrue(UpdatePolicy.sameSigners(setOf("a"),setOf("a")));assertFalse(UpdatePolicy.sameSigners(setOf("a"),setOf("b")));assertFalse(UpdatePolicy.sameSigners(emptySet(),emptySet()));assertFalse(UpdatePolicy.sameSigners(setOf("a"),setOf("a","b")))}
}
