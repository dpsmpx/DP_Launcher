// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test
class BackupCryptoTest {
    private val password="secret test password".toCharArray()
    @Test fun roundTripAndRandomNonce(){
        val m=BackupCrypto.newMaterial(password)
        try{
            val a=BackupCrypto.encrypt("Привет",m);val b=BackupCrypto.encrypt("Привет",m)
            assertNotEquals(a,b);assertTrue(BackupCrypto.encrypted(a));assertEquals("Привет",BackupCrypto.decrypt(a,password))
        }finally{m.key.fill(0)}
    }
    @Test fun wrongPassword(){
        val m=BackupCrypto.newMaterial(password)
        try{val raw=BackupCrypto.encrypt("data",m);assertTrue(runCatching{BackupCrypto.decrypt(raw,"bad".toCharArray())}.isFailure)}finally{m.key.fill(0)}
    }
    @Test fun tamperingAndVersion(){
        val m=BackupCrypto.newMaterial(password)
        try{
            val raw=BackupCrypto.encrypt("data",m);val parts=raw.split('\n').toMutableList()
            val bytes=java.util.Base64.getDecoder().decode(parts[4]);bytes[0]=(bytes[0].toInt() xor 1).toByte();parts[4]=java.util.Base64.getEncoder().encodeToString(bytes)
            assertTrue(runCatching{BackupCrypto.decrypt(parts.joinToString("\n"),password)}.isFailure)
            assertTrue(runCatching{BackupCrypto.decrypt(raw.replaceFirst("600000","1"),password)}.isFailure)
        }finally{m.key.fill(0)}
    }
}
