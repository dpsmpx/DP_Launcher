// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test
class RestoreTransactionTest{
    private class Fake{
        var disk="old";var prefs="old";var journal:String?=null
        var failNew=false;var failOld=false
        var prepareValue:((String)->String?)?=null
        var afterApply:((String)->Unit)?=null
        var clearFails=false
        val engine=RestoreTransaction(
            pending={journal},prepare={v:String->journal=if(prepareValue==null)v else prepareValue?.invoke(v)},
            apply={v->disk=v;if((v=="new"&&failNew)||(v=="old"&&failOld))error("simulated failure");prefs=v;afterApply?.invoke(v)},
            clear={if(!clearFails)journal=null}
        )
    }
    @Test fun commit(){val f=Fake();f.engine.replace("old","new");assertEquals("new",f.disk);assertEquals("new",f.prefs);assertNull(f.journal)}
    @Test fun rollback(){val f=Fake();f.failNew=true;assertTrue(runCatching{f.engine.replace("old","new")}.isFailure);assertEquals("old",f.disk);assertEquals("old",f.prefs);assertNull(f.journal)}
    @Test fun interruption(){val f=Fake();f.journal="old";f.disk="new";assertTrue(f.engine.recover());assertEquals("old",f.disk);assertEquals("old",f.prefs);assertFalse(f.engine.recover())}
    @Test fun retryFailedRollback(){val f=Fake();f.failNew=true;f.failOld=true;assertTrue(runCatching{f.engine.replace("old","new")}.isFailure);assertEquals("old",f.journal);f.failOld=false;assertTrue(f.engine.recover());assertNull(f.journal)}
    @Test fun missingOrChangedPreparedJournalNeverMutatesStores(){
        for(value in listOf(null,"unexpected")){
            val f=Fake();f.prepareValue={value}
            assertTrue(runCatching{f.engine.replace("old","new")}.isFailure)
            assertEquals("old",f.disk);assertEquals("old",f.prefs);assertEquals(value,f.journal)
        }
    }
    @Test fun changedJournalDuringApplyIsNotAppliedOrCleared(){
        val f=Fake();f.afterApply={if(it=="new")f.journal="unexpected"}
        assertTrue(runCatching{f.engine.replace("old","new")}.isFailure)
        assertEquals("new",f.disk);assertEquals("new",f.prefs);assertEquals("unexpected",f.journal)
    }
    @Test fun changedJournalDuringRecoveryIsRetained(){
        val f=Fake();f.journal="old";f.disk="new";f.afterApply={f.journal="unexpected"}
        assertTrue(runCatching{f.engine.recover()}.isFailure)
        assertEquals("old",f.disk);assertEquals("unexpected",f.journal)
    }
    @Test fun unsuccessfulClearIsNotAcknowledgedAndCanBeRetried(){
        val f=Fake();f.clearFails=true
        assertTrue(runCatching{f.engine.replace("old","new")}.isFailure)
        assertEquals("old",f.disk);assertEquals("old",f.prefs);assertEquals("old",f.journal)
        f.clearFails=false;assertTrue(f.engine.recover());assertNull(f.journal)
    }
    @Test fun unresolvedJournalIsNeverOverwritten(){
        val f=Fake();f.journal="unresolved"
        assertTrue(runCatching{f.engine.replace("old","new")}.isFailure)
        assertEquals("unresolved",f.journal);assertEquals("old",f.disk);assertEquals("old",f.prefs)
    }
}
