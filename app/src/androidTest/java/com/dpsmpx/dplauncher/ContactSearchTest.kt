// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.Manifest
import android.app.UiAutomation
import android.content.ContentProviderOperation
import android.content.pm.PackageManager
import android.os.Build
import android.os.CancellationSignal
import android.os.OperationCanceledException
import android.os.ParcelFileDescriptor
import android.provider.ContactsContract
import android.provider.ContactsContract.RawContacts
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ContactSearchTest{
    @Test fun disposableProviderSearchesRealNamesNumbersAndCancels(){
        assumeTrue(InstrumentationRegistry.getArguments().getString("dpDisposable")=="true")
        assertTrue("Fixture must never write to a physical device",
            Build.HARDWARE in listOf("ranchu","goldfish")||Build.FINGERPRINT.startsWith("generic"))
        val inst=InstrumentationRegistry.getInstrumentation()
        val context=inst.targetContext
        val automation=inst.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
        for(permission in listOf(Manifest.permission.READ_CONTACTS,Manifest.permission.WRITE_CONTACTS)){
            if(context.checkSelfPermission(permission)!=PackageManager.PERMISSION_GRANTED){
                ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(
                    "pm grant "+context.packageName+" "+permission)).bufferedReader().use{it.readText()}
            }
            assertEquals("Fixture permission "+permission,PackageManager.PERMISSION_GRANTED,context.checkSelfPermission(permission))
        }
        // Only this disposable emulator retains grants; revoking a runtime permission can kill the test process.
        val marker="DpFixture"+java.util.UUID.randomUUID().toString().replace("-","")
        val resolver=context.contentResolver
        val ops=arrayListOf(
            ContentProviderOperation.newInsert(RawContacts.CONTENT_URI).withValue(RawContacts.ACCOUNT_TYPE,null)
                .withValue(RawContacts.ACCOUNT_NAME,null).build(),
            ContentProviderOperation.newInsert(Data.CONTENT_URI).withValueBackReference(Data.RAW_CONTACT_ID,0)
                .withValue(Data.MIMETYPE,StructuredName.CONTENT_ITEM_TYPE)
                .withValue(StructuredName.GIVEN_NAME,marker).withValue(StructuredName.FAMILY_NAME,"Иванов").build()
        )
        for(number in listOf("+1 202 555 0107","+12025550107","+1 202 555 0108")){
            ops.add(ContentProviderOperation.newInsert(Data.CONTENT_URI).withValueBackReference(Data.RAW_CONTACT_ID,0)
                .withValue(Data.MIMETYPE,Phone.CONTENT_ITEM_TYPE).withValue(Phone.NUMBER,number)
                .withValue(Phone.TYPE,Phone.TYPE_MOBILE).build())
        }
        val rawUri=requireNotNull(resolver.applyBatch(ContactsContract.AUTHORITY,ops)[0].uri)
        try{
            val found=ContactSearch.find(context,marker,CancellationSignal())
            assertEquals(2,found.size)
            assertEquals(setOf("12025550107","12025550108"),found.map{it.number.filter(Char::isDigit)}.toSet())
            val reverse=ContactSearch.find(context,"Иванов "+marker,CancellationSignal())
            assertEquals(2,reverse.size)
            assertTrue(ContactSearch.find(context,"2025550108",CancellationSignal()).any{it.name.contains(marker)})
            val cancelled=CancellationSignal().apply{cancel()}
            try{ContactSearch.find(context,marker,cancelled);fail("Cancelled query was executed")}
            catch(expected:OperationCanceledException){/* expected */}
        }finally{
            resolver.delete(rawUri,null,null)
        }
    }
}
