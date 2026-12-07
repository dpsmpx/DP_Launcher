// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test
class RestoreTransactionTest{
    private class Fake{
        var disk="old";var prefs="old";var journal:String?=null
        var failNew=false;var failOld=false
        val engine=RestoreTransaction(
            pending={journal},prepare={v:String->journal=v},
            apply={v->disk=v;if((v=="new"&&failNew)||(v=="old"&&failOld))error("simulated failure");prefs=v},
            clear={journal=null}
        )
    }
    @Test fun commit(){val f=Fake();f.engine.replace("old","new");assertEquals("new",f.disk);assertEquals("new",f.prefs);assertNull(f.journal)}
    @Test fun rollback(){val f=Fake();f.failNew=true;assertTrue(runCatching{f.engine.replace("old","new")}.isFailure);assertEquals("old",f.disk);assertEquals("old",f.prefs);assertNull(f.journal)}
    @Test fun interruption(){val f=Fake();f.journal="old";f.disk="new";assertTrue(f.engine.recover());assertEquals("old",f.disk);assertEquals("old",f.prefs);assertFalse(f.engine.recover())}
    @Test fun retryFailedRollback(){val f=Fake();f.failNew=true;f.failOld=true;assertTrue(runCatching{f.engine.replace("old","new")}.isFailure);assertEquals("old",f.journal);f.failOld=false;assertTrue(f.engine.recover());assertNull(f.journal)}
}
