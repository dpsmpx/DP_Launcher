// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import org.junit.Assert.*
import org.junit.Test

class WidgetHostPolicyTest{
    @Test fun recoveryRequiresLostOwnershipAndExactPinnedProvider(){
        val provider="pkg/pkg.Widget"
        assertTrue(WidgetRecoveryPolicy.eligible(7,emptySet(),provider,provider))
        assertFalse(WidgetRecoveryPolicy.eligible(7,null,provider,provider))
        assertFalse(WidgetRecoveryPolicy.eligible(7,setOf(7),provider,provider))
        assertFalse(WidgetRecoveryPolicy.eligible(7,emptySet(),null,provider))
        assertFalse(WidgetRecoveryPolicy.eligible(7,emptySet(),"",""))
        assertFalse(WidgetRecoveryPolicy.eligible(7,emptySet(),provider,"other"))
        assertFalse(WidgetRecoveryPolicy.eligible(7,emptySet(),provider,null))
    }
    @Test fun replacementPreservesOrderAndBothOrientationLayouts(){
        val old=WidgetRecord(7,192,true,3,8,2,4,128,256,false,true)
        val records=listOf(WidgetRecord(1),old,WidgetRecord(2),WidgetRecord(3))
        assertEquals(listOf(records[0],old.copy(id=9),records[2],records[3]),
            WidgetRecoveryPolicy.replacement(records,7,9))
        assertNull(WidgetRecoveryPolicy.replacement(records,7,2))
        assertNull(WidgetRecoveryPolicy.replacement(records,7,7))
        assertNull(WidgetRecoveryPolicy.replacement(records,8,9))
        assertNull(WidgetRecoveryPolicy.replacement(records,7,-1))
    }
    @Test fun providerPresentationDetectsChangesWithoutChangingWidgetId(){
        val revision=WidgetProviderRevision("pkg/pkg.Widget",null,120,80,40,40,3,2,1,0,0,17,1)
        val ready=WidgetPresentation(WidgetBindingHealth.READY,revision)
        val before=mapOf(7 to ready,8 to ready)
        assertEquals(before,mapOf(7 to ready.copy(revision=revision.copy()),8 to ready))
        for(changed in listOf(revision.copy(minimumWidth=240),revision.copy(resizeMode=0),
            revision.copy(targetHeight=2),revision.copy(initialLayout=18),revision.copy(configuration="pkg/pkg.Configure"),
            revision.copy(maximumHeight=400),revision.copy(resizeHeight=60))){
            assertNotEquals(before,mapOf(7 to ready.copy(revision=changed),8 to ready))
        }
        assertNotEquals(before,mapOf(7 to WidgetPresentation(WidgetBindingHealth.NOT_OWNED,null),8 to ready))
        assertNotEquals(before,mapOf(8 to ready))
    }
    @Test fun restoredRequestMustMatchIdAndDurableSequence(){
        assertTrue(WidgetBindingFlow.sameRestoredRequest(7,0,7,0))
        assertTrue(WidgetBindingFlow.sameRestoredRequest(7,null,7,null))
        assertFalse(WidgetBindingFlow.sameRestoredRequest(7,0,7,1))
        assertFalse(WidgetBindingFlow.sameRestoredRequest(7,null,7,0))
        assertFalse(WidgetBindingFlow.sameRestoredRequest(7,0,7,null))
        assertFalse(WidgetBindingFlow.sameRestoredRequest(8,0,7,0))
        assertFalse(WidgetBindingFlow.sameRestoredRequest(-1,null,-1,null))
        assertFalse(WidgetBindingFlow.sameRestoredRequest(7,-1,7,-1))
        assertFalse(WidgetBindingFlow.sameRestoredRequest(7,8192,7,8192))
    }
    @Test fun externalConsentAndCompletionRequireLegalStagesAndCurrentProvider(){
        for(stage in -1..3)for(flag in listOf(false,true))for(matches in listOf(false,true)){
            assertEquals(stage==0&&flag,WidgetBindingFlow.mayRequestBind(stage,flag))
            assertEquals(stage in 0..1&&flag&&matches,WidgetBindingFlow.mayRequestConfigure(stage,flag,matches))
            assertEquals(matches&&(if(flag)stage==2 else stage in 0..1),
                WidgetBindingFlow.mayComplete(stage,flag,matches))
        }
    }
    @Test fun requestCodesAreDisjointAndNeverWrap(){
        val used=mutableSetOf<Int>()
        for(sequence in 0 until WidgetRequestCodes.CAPACITY){
            for(stage in 1..2){
                val code=requireNotNull(WidgetRequestCodes.code(sequence,stage))
                assertTrue(code in 0..65535)
                assertTrue(WidgetRequestCodes.reserved(code))
                assertTrue(used.add(code))
            }
        }
        assertFalse(WidgetRequestCodes.LEGACY_BIND in used)
        assertFalse(WidgetRequestCodes.LEGACY_CONFIG in used)
        assertEquals(0,WidgetRequestCodes.next(-1))
        assertEquals(1,WidgetRequestCodes.next(0))
        assertNull(WidgetRequestCodes.next(WidgetRequestCodes.CAPACITY-1))
        assertNull(WidgetRequestCodes.next(-2))
        assertNull(WidgetRequestCodes.next(Int.MAX_VALUE))
        assertNull(WidgetRequestCodes.code(-1,1))
        assertNull(WidgetRequestCodes.code(WidgetRequestCodes.CAPACITY,2))
        assertNull(WidgetRequestCodes.code(0,0))
        assertNull(WidgetRequestCodes.code(0,3))
        assertEquals(821,WidgetRequestCodes.code(null,1))
        assertEquals(822,WidgetRequestCodes.code(null,2))
        assertFalse(WidgetRequestCodes.reserved(820))
        assertFalse(WidgetRequestCodes.reserved(823))
        assertFalse(WidgetRequestCodes.reserved(0x8000))
    }
    @Test fun hostFailureIsDistinctFromMissingOwnershipAndProvider(){
        assertEquals(WidgetBindingHealth.HOST_UNAVAILABLE,WidgetBindingHealth.resolve(7,null,true))
        assertEquals(WidgetBindingHealth.NOT_OWNED,WidgetBindingHealth.resolve(7,setOf(8),true))
        assertEquals(WidgetBindingHealth.NOT_OWNED,WidgetBindingHealth.resolve(-1,setOf(-1),true))
        assertEquals(WidgetBindingHealth.PROVIDER_UNAVAILABLE,WidgetBindingHealth.resolve(7,setOf(7),false))
        assertEquals(WidgetBindingHealth.READY,WidgetBindingHealth.resolve(7,setOf(7),true))
    }
    @Test fun providerIdentityMismatchIsDistinctAndNeverAuthorizesDeletion(){
        val a="pkg/.First";val b="pkg/.Second"
        assertEquals(WidgetBindingHealth.PROVIDER_CHANGED,WidgetBindingHealth.resolve(7,setOf(7),true,false))
        assertEquals(WidgetBindingHealth.PROVIDER_UNAVAILABLE,WidgetBindingHealth.resolve(7,setOf(7),false,false))
        assertTrue(WidgetProviderIdentity.matches(null,a))
        assertTrue(WidgetProviderIdentity.matches(a,a))
        assertFalse(WidgetProviderIdentity.matches(a,b))
        assertFalse(WidgetProviderIdentity.matches("",a))
        assertFalse(WidgetProviderIdentity.matches(null,""))
        assertTrue(WidgetProviderIdentity.mayDelete(a,a))
        assertTrue(WidgetProviderIdentity.mayDelete(a,null))
        assertTrue(WidgetProviderIdentity.mayDelete(null,null))
        assertFalse(WidgetProviderIdentity.mayDelete(a,b))
        assertFalse(WidgetProviderIdentity.mayDelete("",null))
        assertFalse(WidgetProviderIdentity.mayDelete(null,""))
    }
    @Test fun onlyLatestViewMayPublishAndRemovalRevokesIt(){
        val epochs=WidgetViewEpoch()
        val first=epochs.activate(7)
        val other=epochs.activate(8)
        val second=epochs.activate(7)
        assertFalse(epochs.isCurrent(7,first))
        assertTrue(epochs.isCurrent(7,second))
        assertTrue(epochs.isCurrent(8,other))
        epochs.forget(7)
        assertFalse(epochs.isCurrent(7,second))
        assertTrue(epochs.isCurrent(8,other))
        assertFalse(epochs.isCurrent(7,epochs.activate(8)))
    }
    @Test fun measuredPixelsBecomePositiveDpAndInvalidGeometryIsRejected(){
        assertEquals(WidgetSizeDp(120,80),WidgetSizeDp.fromPixels(360,240,3f))
        assertEquals(WidgetSizeDp(1,1),WidgetSizeDp.fromPixels(1,1,3f))
        assertEquals(WidgetSizeDp(100,50),WidgetSizeDp.fromPixels(201,101,2f))
        for(d in listOf(0f,-1f,Float.NaN,Float.POSITIVE_INFINITY)){
            assertNull(WidgetSizeDp.fromPixels(120,120,d))
        }
        assertNull(WidgetSizeDp.fromPixels(0,100,2f))
        assertNull(WidgetSizeDp.fromPixels(100,-1,2f))
        assertNull(WidgetSizeDp.fromPixels(100,100,Float.MIN_VALUE))
    }
    @Test fun onlySuccessfulSizeDeliverySuppressesDuplicateUpdates(){
        val delivery=WidgetSizeDelivery()
        val a=WidgetSizeDp(120,80);val b=WidgetSizeDp(80,120)
        assertTrue(delivery.needs(a));assertTrue(delivery.needs(a))
        delivery.delivered(a);assertFalse(delivery.needs(a))
        assertTrue(delivery.needs(b));assertFalse(delivery.needs(a))
        delivery.delivered(b);assertFalse(delivery.needs(b));assertTrue(delivery.needs(a))
        assertTrue(WidgetSizeDelivery().needs(b))
    }
}
