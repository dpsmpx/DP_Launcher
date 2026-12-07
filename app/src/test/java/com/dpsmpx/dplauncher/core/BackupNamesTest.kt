// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test
class BackupNamesTest{
    private fun name(n:Long)="dp-launcher-"+n+"-12345678-1234-1234-1234-123456789abc.dpb"
    @Test fun onlyOwned(){assertTrue(BackupNames.owned(name(1700000000000L)));assertFalse(BackupNames.owned("other.json"));assertFalse(BackupNames.owned("dp-launcher-incomplete-123.tmp"))}
    @Test fun retention(){val a=name(1700000000000L);val b=name(1700000000001L);val c=name(1700000000002L);assertEquals(listOf(a),BackupNames.expired(listOf(a,b,c,"important.json",b),2))}
    @Test fun listOnlyCompletedUnambiguousCopies(){
        val a=name(1700000000000L);val b=name(1700000000001L);val c=name(1700000000002L)
        assertEquals(listOf(c,a),BackupNames.listed(listOf(a,b,b,c,"other.json","dp-launcher-incomplete-x.tmp")))
        assertEquals(1700000000002L,BackupNames.timestamp(c))
        assertNull(BackupNames.timestamp("other.json"))
    }
}
