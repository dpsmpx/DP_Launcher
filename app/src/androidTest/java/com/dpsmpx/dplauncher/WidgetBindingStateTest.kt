// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.WidgetRecord
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WidgetBindingStateTest{
    private fun isolated(test:(SharedPreferences,()->WidgetBindingState)->Unit){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val name="widget-test-"+java.util.UUID.randomUUID()
        val prefs=context.getSharedPreferences(name,Context.MODE_PRIVATE)
        val open={WidgetBindingState(prefs)}
        try{test(prefs,open)}finally{context.deleteSharedPreferences(name)}
    }
    private val component=ComponentName("test.provider","test.provider.Widget")
    @Test fun replacementIsDurableAtomicAndCancellationKeepsOriginal(){
        isolated{prefs,open->
            val state=open()
            for(id in 1..WidgetRecord.MAX_COUNT){assertTrue(state.begin(id,component));assertTrue(state.complete())}
            val old=WidgetRecord(2,192,true,3,8,2,4,128,256,false,true)
            assertTrue(state.update(old))
            val before=state.records()
            assertFalse(state.begin(8,component))
            assertFalse(state.begin(8,ComponentName("other","other.Widget"),replacement=2))
            assertTrue(state.begin(8,component,replacement=2))
            assertEquals(2,open().pendingReplacement())
            assertEquals(old.copy(id=8),open().pendingRecord())
            assertEquals(before,open().records())
            assertTrue(open().clearPending())
            assertEquals(before,open().records())
            assertEquals(component.flattenToString(),open().providerIdentity(2))
            assertTrue(open().begin(9,component,replacement=2))
            assertTrue(open().stage(1))
            assertTrue(open().complete())
            assertEquals(before.map{if(it.id==2)old.copy(id=9)else it},open().records())
            assertNull(open().providerIdentity(2))
            assertEquals(component.flattenToString(),open().providerIdentity(9))
            assertFalse(open().hasPendingMetadata())
            assertFalse(prefs.contains("pendingReplacement"))
        }
    }
    @Test fun malformedOrChangedReplacementCannotComplete(){
        isolated{prefs,open->
            val state=open()
            assertTrue(state.begin(2,component));assertTrue(state.complete())
            assertTrue(state.begin(8,component,replacement=2))
            val before=state.records()
            check(prefs.edit().putString("provider_identity_2","other/other.Widget").commit())
            assertFalse(open().complete());assertEquals(before,open().records())
            check(prefs.edit().putString("pendingReplacement","2").commit())
            assertFalse(open().complete());assertNull(open().cancellablePendingId())
            assertTrue(open().discardUnverifiedPending())
            assertEquals(before,open().records())
        }
    }
    @Test fun durableSequenceDistinguishesReusedIdAcrossSavedInstances(){
        isolated{_,open->
            val state=open()
            assertTrue(state.begin(123,component))
            val old=state.pendingSequence()
            assertNotNull(old)
            assertTrue(state.stage(1))
            assertEquals(old,open().pendingSequence())
            assertTrue(state.clearPending())
            assertNull(open().pendingSequence())
            assertTrue(open().begin(123,component))
            val current=open().pendingSequence()
            assertNotNull(current)
            assertNotEquals(old,current)
            assertFalse(com.dpsmpx.dplauncher.core.WidgetBindingFlow.sameRestoredRequest(123,old,123,current))
            assertTrue(com.dpsmpx.dplauncher.core.WidgetBindingFlow.sameRestoredRequest(123,current,123,current))
            assertTrue(open().clearPending())
        }
    }
    @Test fun pendingAndActiveSurviveReopen(){
        isolated{_,open->
            val state=open()
            assertTrue(state.begin(123,component,true));assertTrue(state.stage(1))
            val restored=open();assertEquals(123,restored.pending());assertEquals(component,restored.component());assertEquals(1,restored.stage())
            assertTrue(restored.stage(2));assertTrue(restored.complete())
            val active=open();assertEquals(listOf(WidgetRecord(123,160,true)),active.records());assertEquals(-1,active.pending());assertNull(active.component())
            assertTrue(active.update(WidgetRecord(123,256,true)));assertEquals(256,open().records().single().heightDp)
            assertTrue(active.clearActive(123));assertTrue(open().records().isEmpty())
        }
    }
    @Test fun decodedRecordSnapshotTracksExternalEditsAndFailsClosed(){
        isolated{prefs,open->
            val state=open()
            assertTrue(state.begin(123,component));assertTrue(state.complete())
            val before=state.records()
            assertSame(before,state.records())
            assertTrue(runCatching{(before as MutableList<WidgetRecord>).clear()}.isFailure)
            assertTrue(open().update(WidgetRecord(123,192)))
            val updated=state.records()
            assertEquals(192,updated.single().heightDp)
            assertEquals(160,before.single().heightDp)
            assertSame(updated,state.records())
            assertTrue(prefs.edit().putString("records","broken").commit())
            assertFalse(state.recordsReadable())
            assertFalse(state.update(WidgetRecord(123,200)))
            assertEquals("broken",prefs.getString("records",null))
            assertTrue(prefs.edit().putInt("records",3).commit())
            assertFalse(state.recordsReadable())
            assertTrue(prefs.edit().remove("records").putInt("active",91).putInt("height",180).commit())
            assertEquals(91,state.records().single().id)
            assertTrue(prefs.edit().putInt("height",220).commit())
            assertEquals(220,state.records().single().heightDp)
        }
    }
    @Test fun rejectsInvalidAndConcurrentAssignments(){
        isolated{_,open->
            val state=open()
            assertFalse(state.begin(-1,component));assertFalse(state.complete())
            assertTrue(state.begin(123,component));assertFalse(state.begin(456,component));assertFalse(state.stage(9))
            assertTrue(state.clearPending());assertEquals(-1,open().pending())
            for(id in 1..WidgetRecord.MAX_COUNT){assertTrue(state.begin(id,component));assertTrue(state.complete())}
            assertFalse(state.begin(789,component));assertFalse(state.update(WidgetRecord(1,321)))
        }
    }
    @Test fun migratesLegacyAndPersistsOrderWithoutRebinding(){
        isolated{prefs,open->
            assertTrue(prefs.edit().putInt("active",91).putInt("height",192).commit())
            val state=open();assertEquals(listOf(WidgetRecord(91,192,false)),state.records())
            assertTrue(state.begin(92,component,true));assertTrue(state.complete())
            assertTrue(state.move(92,-1));assertEquals(listOf(92,91),open().records().map{it.id})
            assertFalse(prefs.contains("active"));assertFalse(prefs.contains("height"))
            assertTrue(state.clearActive(92));assertEquals(listOf(WidgetRecord(91,192,false)),open().records())
        }
    }
    @Test fun gridAnchorsPersistIndependentlyAndLegacyDefaultsToShelf(){
        isolated{prefs,open->
            assertTrue(prefs.edit().putString("records","[{\"id\":12,\"height\":160,\"half\":true}]").commit())
            val before=open().records().single()
            assertNull(before.portraitSlot);assertNull(before.landscapeSlot)
            val placed=before.at(com.dpsmpx.dplauncher.core.Orientation.PORTRAIT,24)
                .at(com.dpsmpx.dplauncher.core.Orientation.LANDSCAPE,5)
            assertTrue(open().update(placed))
            assertEquals(placed,open().records().single())
            assertFalse(open().update(placed.copy(portraitSlot=-1)))
            assertTrue(open().update(placed.at(com.dpsmpx.dplauncher.core.Orientation.PORTRAIT,null)))
            assertNull(open().records().single().portraitSlot)
            assertEquals(5,open().records().single().landscapeSlot)
        }
    }
    @Test fun independentHeightAndShelfWidthPreserveLegacyDefaults(){
        isolated{prefs,open->
            assertTrue(prefs.edit().putString("records","[{\"id\":12,\"height\":160,\"half\":true}]").commit())
            val before=open().records().single()
            val p=com.dpsmpx.dplauncher.core.Orientation.PORTRAIT
            val l=com.dpsmpx.dplauncher.core.Orientation.LANDSCAPE
            assertEquals(160,before.height(p));assertEquals(160,before.height(l))
            val after=before.withHeight(p,192).withHeight(l,128).withHalf(p,false)
            assertTrue(open().update(after));assertEquals(after,open().records().single())
            assertEquals(192,after.height(p));assertEquals(128,after.height(l))
            assertFalse(after.half(p));assertTrue(after.half(l))
            assertFalse(open().update(after.withHeight(l,321)))
            assertTrue(open().update(after.withHeight(p,null).withHalf(p,null)))
            assertEquals(160,open().records().single().height(p))
            assertTrue(open().records().single().half(p))
        }
    }
    @Test fun independentGridWidthsSurviveReopen(){
        isolated{_,open->
            val state=open()
            assertTrue(state.begin(123,component,true));assertTrue(state.complete())
            val before=state.records().single()
            assertNull(before.portraitSpan);assertNull(before.landscapeSpan)
            val changed=before.copy(portraitSpan=2,landscapeSpan=5)
            assertTrue(state.update(changed));assertEquals(changed,open().records().single())
            assertFalse(state.update(changed.copy(portraitSpan=0)))
            assertTrue(state.update(changed.copy(portraitSpan=null)))
            assertEquals(5,open().records().single().landscapeSpan)
        }
    }
    @Test fun corruptGridAnchorIsNotSilentlyOverwritten(){
        isolated{prefs,open->
            val raw="[{\"id\":12,\"height\":160,\"half\":true,\"portraitSlot\":-1}]"
            assertTrue(prefs.edit().putString("records",raw).commit())
            assertFalse(open().update(WidgetRecord(12)))
            assertEquals(raw,prefs.getString("records",null))
        }
    }
    @Test fun pendingStageCannotMoveBackwardsOrDeleteActiveId(){
        isolated{prefs,open->
            val state=open()
            assertTrue(state.begin(123,component))
            assertTrue(state.stage(1))
            assertTrue(state.stage(2))
            assertFalse(state.stage(1))
            assertEquals(123,state.cancellablePendingId())
            assertTrue(state.complete())
            check(prefs.edit().putInt("pending",123).putString("component",component.flattenToString())
                .putInt("stage",1).commit())
            assertNull(state.cancellablePendingId())
            assertFalse(state.stage(2))
            assertFalse(state.complete())
            assertEquals(listOf(123),state.records().map{it.id})
        }
    }
    @Test fun malformedPendingMetadataFailsClosed(){
        isolated{prefs,open->
            val state=open()
            assertTrue(state.begin(123,component))
            check(prefs.edit().putString("stage","1").commit())
            val before=prefs.all
            assertTrue(state.hasPendingMetadata())
            assertEquals(-1,state.pending())
            assertNull(state.cancellablePendingId())
            assertFalse(state.begin(456,component))
            assertFalse(state.complete())
            assertFalse(state.stage(2))
            assertEquals(before,prefs.all)
        }
    }
    @Test fun coercibleRecordFieldsAreNotAccepted(){
        isolated{prefs,open->
            for(raw in listOf(
                """[{"id":"12","height":160,"half":true}]""",
                """[{"id":12,"height":160.5,"half":true}]""",
                """[{"id":12,"height":160,"half":"true"}]"""
            )){
                assertTrue(prefs.edit().putString("records",raw).commit())
                assertFalse(open().begin(34,component))
                assertEquals(raw,prefs.getString("records",null))
            }
        }
    }
    @Test fun explicitPendingRepairPreservesActiveRecordsAndOtherPreferences(){
        isolated{prefs,open->
            val state=open()
            assertTrue(state.begin(123,component));assertTrue(state.complete())
            val before=prefs.getString("records",null)
            check(prefs.edit().putInt("pending",123).putString("component",component.flattenToString())
                .putInt("stage",1).putString("private_marker","keep").commit())
            assertTrue(state.recordsReadable())
            assertNull(state.cancellablePendingId())
            assertTrue(state.discardUnverifiedPending())
            assertFalse(state.hasPendingMetadata())
            assertEquals(before,prefs.getString("records",null))
            assertEquals("keep",prefs.getString("private_marker",null))
            assertEquals(listOf(123),open().records().map{it.id})
            assertFalse(state.discardUnverifiedPending())
            assertTrue(state.begin(456,component))
            // A well-formed pending ID must go through the ordinary host cancellation.
            assertFalse(state.discardUnverifiedPending())
            assertEquals(456,state.cancellablePendingId())
        }
    }
    @Test fun repairRefusesCorruptActiveRecordsButCanClearMalformedPending(){
        isolated{prefs,open->
            val state=open()
            check(prefs.edit().putString("records","broken").putString("pending","bad").commit())
            val before=prefs.all
            assertFalse(state.recordsReadable())
            assertFalse(state.discardUnverifiedPending())
            assertEquals(before,prefs.all)
            check(prefs.edit().putString("records","[]").commit())
            assertTrue(state.recordsReadable())
            assertTrue(state.discardUnverifiedPending())
            assertFalse(state.hasPendingMetadata())
            assertEquals("[]",prefs.getString("records",null))
        }
    }
    @Test fun providerPinIsDurableAcrossEditMoveAndExplicitRemoval(){
        isolated{_,open->
            val state=open()
            val second=ComponentName("test.other","test.other.Widget")
            assertTrue(state.begin(123,component));assertTrue(state.complete())
            assertTrue(state.begin(456,second));assertTrue(state.complete())
            assertEquals(component.flattenToString(),open().providerIdentity(123))
            assertEquals(second.flattenToString(),open().providerIdentity(456))
            assertTrue(open().update(WidgetRecord(123,192,true)))
            assertTrue(open().move(456,-1))
            assertEquals(component.flattenToString(),open().providerIdentity(123))
            assertTrue(open().clearActive(123))
            assertNull(open().providerIdentity(123))
            assertEquals(second.flattenToString(),open().providerIdentity(456))
            assertTrue(open().begin(123,second));assertTrue(open().complete())
            assertEquals(second.flattenToString(),open().providerIdentity(123))
        }
    }
    @Test fun legacyAndDamagedPinsAreNotConfused(){
        isolated{prefs,open->
            assertTrue(prefs.edit().putInt("active",91).putInt("height",192).commit())
            assertNull(open().providerIdentity(91))
            assertTrue(prefs.edit().putInt("provider_identity_91",42).commit())
            assertEquals("",open().providerIdentity(91))
            assertTrue(prefs.edit().putString("provider_identity_91","invalid").commit())
            assertEquals("",open().providerIdentity(91))
            assertTrue(open().update(WidgetRecord(91,192)))
            assertEquals("",open().providerIdentity(91))
            assertTrue(open().clearActive(91))
            assertNull(open().providerIdentity(91))
        }
    }
    @Test fun durableRequestPairRejectsPreviousBindingAndPreviousStage(){
        isolated{_,open->
            val first=open()
            assertTrue(first.begin(123,component))
            assertNull(first.requestCode(1))
            assertTrue(first.stage(1))
            val oldBind=requireNotNull(first.requestCode(1))
            assertTrue(open().matchesRequest(oldBind))
            assertTrue(first.stage(2))
            val oldConfig=requireNotNull(first.requestCode(2))
            assertFalse(open().matchesRequest(oldBind))
            assertTrue(open().matchesRequest(oldConfig))
            assertTrue(first.clearPending())
            assertFalse(open().matchesRequest(oldConfig))
            assertTrue(open().begin(123,component))
            assertTrue(open().stage(1))
            val newBind=requireNotNull(open().requestCode(1))
            assertNotEquals(oldBind,newBind)
            assertFalse(open().matchesRequest(oldBind))
            assertFalse(open().matchesRequest(oldConfig))
            assertTrue(open().matchesRequest(newBind))
            assertTrue(open().stage(2))
            assertFalse(open().matchesRequest(newBind))
            assertTrue(open().complete())
            assertNull(open().requestCode(2))
        }
    }
    @Test fun legacyPendingUsesLegacyPairOnlyUntilCompletion(){
        isolated{prefs,open->
            check(prefs.edit().putInt("pending",123).putString("component",component.flattenToString())
                .putInt("stage",1).commit())
            assertTrue(open().matchesRequest(821))
            assertFalse(open().matchesRequest(822))
            assertTrue(open().stage(2))
            assertTrue(open().matchesRequest(822))
            assertTrue(open().complete())
            assertTrue(open().begin(456,component))
            assertTrue(open().stage(1))
            assertFalse(open().matchesRequest(821))
            assertFalse(open().matchesRequest(822))
        }
    }
    @Test fun corruptedRequestPairCannotAuthorizeCallbacksOrCompletion(){
        isolated{prefs,open->
            assertTrue(open().begin(123,component))
            assertTrue(open().stage(1))
            val old=requireNotNull(open().requestCode(1))
            check(prefs.edit().remove("pendingRequestSequence").commit())
            assertFalse(open().matchesRequest(old))
            assertFalse(open().matchesRequest(821))
            assertFalse(open().complete())
            assertNull(open().cancellablePendingId())
            assertTrue(open().discardUnverifiedPending())
            assertTrue(open().begin(456,component))
            assertTrue(open().stage(1))
            assertNotEquals(old,open().requestCode(1))
        }
    }
    @Test fun invalidCounterAndExhaustionDoNotCreatePendingState(){
        isolated{prefs,open->
            check(prefs.edit().putString("widgetRequestCounter","bad").commit())
            assertFalse(open().begin(123,component))
            assertFalse(open().hasPendingMetadata())
            check(prefs.edit().putInt("widgetRequestCounter",8191).commit())
            assertFalse(open().begin(123,component))
            assertFalse(open().hasPendingMetadata())
        }
    }
    @Test fun corruptRecordsCannotBeOverwritten(){
        isolated{prefs,open->
            assertTrue(prefs.edit().putString("records","not json").commit())
            val state=open();assertFalse(state.begin(12,component));assertFalse(state.update(WidgetRecord(12)))
            assertEquals("not json",prefs.getString("records",null))
        }
    }
}
