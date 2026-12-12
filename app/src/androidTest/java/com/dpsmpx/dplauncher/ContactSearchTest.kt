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
    @Test fun boundedCursorDistinguishesExactLimitFromLookaheadAndCloses(){
        fun cursor(count:Int)=android.database.MatrixCursor(arrayOf("name","number")).apply{
            repeat(count){addRow(arrayOf("Demo "+it,"12345"+it))}
        }
        for(count in 0..4){
            val source=cursor(count)
            val result=ContactSearch.scan(source,"Demo",CancellationSignal(),2)
            assertEquals(count>2,result.truncated)
            assertEquals(minOf(count,2),result.hits.size)
            assertTrue(source.isClosed)
        }
        val displayCapped=cursor(4)
        val capped=ContactSearch.scan(displayCapped,"Demo",CancellationSignal(),4,resultLimit=2)
        assertFalse(capped.truncated);assertTrue(capped.moreMatches);assertEquals(2,capped.hits.size)
        assertTrue(displayCapped.isClosed)
        val excluded=cursor(3)
        val partial=ContactSearch.scan(excluded,"Demo",CancellationSignal(),2){true}
        assertTrue(partial.truncated);assertTrue(partial.hits.isEmpty());assertTrue(excluded.isClosed)
        val unavailable=runCatching{ContactSearch.scan(null,"Demo",CancellationSignal(),2)}
        assertTrue(unavailable.exceptionOrNull() is IllegalStateException)
        val cancelled=cursor(3)
        val signal=CancellationSignal()
        val error=runCatching{ContactSearch.scan(cancelled,"Demo",signal,2){signal.cancel();false}}.exceptionOrNull()
        assertTrue(error is OperationCanceledException);assertTrue(cancelled.isClosed)
        val preCancelled=cursor(1)
        assertTrue(runCatching{ContactSearch.scan(preCancelled,"Demo",CancellationSignal().apply{cancel()},2)}
            .exceptionOrNull() is OperationCanceledException)
        assertTrue(preCancelled.isClosed)
    }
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
            val result=ContactSearch.find(context,marker,CancellationSignal())
            assertFalse(result.truncated)
            val found=result.hits
            assertEquals(2,found.size)
            assertEquals(setOf("12025550107","12025550108"),found.map{it.number.filter(Char::isDigit)}.toSet())
            val reverse=ContactSearch.find(context,"Иванов "+marker,CancellationSignal()).hits
            assertEquals(2,reverse.size)
            assertTrue(ContactSearch.find(context,"2025550108",CancellationSignal()).hits.any{it.name.contains(marker)})
            val cancelled=CancellationSignal().apply{cancel()}
            try{ContactSearch.find(context,marker,cancelled);fail("Cancelled query was executed")}
            catch(expected:OperationCanceledException){/* expected */}
            verifySearchUi(context,marker)
            // Add only reserved fictional numbers to this same fixture.
            val rawId=android.content.ContentUris.parseId(rawUri)
            val additional=(20..52).map{suffix->
                ContentProviderOperation.newInsert(Data.CONTENT_URI).withValue(Data.RAW_CONTACT_ID,rawId)
                    .withValue(Data.MIMETYPE,Phone.CONTENT_ITEM_TYPE)
                    .withValue(Phone.NUMBER,"+1 202 555 01"+suffix.toString().padStart(2,'0'))
                    .withValue(Phone.TYPE,Phone.TYPE_MOBILE).build()
            }
            resolver.applyBatch(ContactsContract.AUTHORITY,ArrayList(additional))
            verifyExpandedSearchUi(context,marker)
        }finally{
            resolver.delete(rawUri,null,null)
        }
    }

    private fun verifySearchUi(context:android.content.Context,marker:String){
        val inst=InstrumentationRegistry.getInstrumentation()
        val prefs=context.getSharedPreferences("contact_search",android.content.Context.MODE_PRIVATE)
        val oldMode=prefs.getString("mode",null)
        val oldEnabled=prefs.all["enabled"] as? Boolean
        try{
            check(prefs.edit().putString("mode","CONTACTS").putBoolean("enabled",true).commit())
            HomeGestureTest().exercise(false){home->
                val field=home.findViewById<android.widget.EditText>(R.id.search_query)
                val list=home.findViewById<android.widget.ListView>(R.id.search_results)
                fun items()=(0 until list.adapter.count).map{list.adapter.getItem(it)}
                fun await(predicate:(List<Any?>)->Boolean){
                    var ready=false
                    val deadline=android.os.SystemClock.uptimeMillis()+10000
                    do{
                        inst.runOnMainSync{ready=predicate(items())}
                        if(!ready)android.os.SystemClock.sleep(80)
                    }while(!ready&&android.os.SystemClock.uptimeMillis()<deadline)
                    assertTrue("Expected contacts search rows",ready)
                }
                inst.runOnMainSync{
                    field.setText("D")
                    val current=items()
                    assertEquals(listOf(SearchRow.ContactShort),current)
                    assertFalse(list.adapter.isEnabled(0))
                }
                inst.runOnMainSync{field.setText(marker)}
                await{it.filterIsInstance<SearchRow.Contact>().size==2}
                inst.runOnMainSync{
                    val current=items()
                    assertEquals(setOf("12025550107","12025550108"),
                        current.filterIsInstance<SearchRow.Contact>().map{it.hit.number.filter(Char::isDigit)}.toSet())
                    assertTrue(current.none{it is SearchRow.Web||it===SearchRow.EmbeddedAction})
                    val index=current.indexOfFirst{it is SearchRow.Contact}
                    assertTrue(list.adapter.isEnabled(index))
                    field.setText(marker+" nonexistent")
                }
                await{it==listOf(SearchRow.ContactEmpty)}
                inst.runOnMainSync{
                    assertFalse(list.adapter.isEnabled(0))
                    assertEquals(context.getString(R.string.search_contacts_empty),
                        (list.adapter.getView(0,null,list) as android.widget.TextView).text.toString())
                    field.setText("")
                    assertEquals(listOf(SearchRow.ContactShort),items())
                }
            }
        }finally{
            check(prefs.edit().apply{
                if(oldMode==null)remove("mode")else putString("mode",oldMode)
                if(oldEnabled==null)remove("enabled")else putBoolean("enabled",oldEnabled)
            }.commit())
        }
    }

    private fun verifyExpandedSearchUi(context:android.content.Context,marker:String){
        val inst=InstrumentationRegistry.getInstrumentation()
        val initial=ContactSearch.find(context,marker,CancellationSignal())
        val expanded=ContactSearch.find(context,marker,CancellationSignal(),60)
        assertFalse(initial.truncated);assertTrue(initial.moreMatches);assertEquals(30,initial.hits.size)
        assertFalse(expanded.truncated);assertFalse(expanded.moreMatches);assertEquals(35,expanded.hits.size)
        assertEquals(initial.hits,expanded.hits.take(30))
        val prefs=context.getSharedPreferences("contact_search",android.content.Context.MODE_PRIVATE)
        val oldMode=prefs.getString("mode",null)
        val oldEnabled=prefs.all["enabled"] as? Boolean
        try{
            check(prefs.edit().putString("mode","CONTACTS").putBoolean("enabled",true).commit())
            HomeGestureTest().exercise(false){home->
                val field=home.findViewById<android.widget.EditText>(R.id.search_query)
                val list=home.findViewById<android.widget.ListView>(R.id.search_results)
                fun items()=(0 until list.adapter.count).map{list.adapter.getItem(it)}
                fun await(hits:Int,more:Boolean){
                    var ready=false
                    val deadline=android.os.SystemClock.uptimeMillis()+10000
                    do{
                        inst.runOnMainSync{
                            val current=items()
                            ready=current.filterIsInstance<SearchRow.Contact>().size==hits&&
                                current.any{it is SearchRow.ContactMore}==more
                        }
                        if(!ready)android.os.SystemClock.sleep(80)
                    }while(!ready&&android.os.SystemClock.uptimeMillis()<deadline)
                    assertTrue("Expected contact result limit $hits, more=$more",ready)
                }
                inst.runOnMainSync{field.setText(marker)}
                await(30,true)
                inst.runOnMainSync{
                    val current=items()
                    val index=current.indexOf(SearchRow.ContactMore(60))
                    assertTrue(index>=0&&list.adapter.isEnabled(index))
                    assertEquals(context.getString(R.string.search_contacts_more,60),
                        (list.adapter.getView(index,null,list) as android.widget.TextView).text.toString())
                    assertTrue(list.performItemClick(android.view.View(home),index,list.adapter.getItemId(index)))
                }
                await(35,false)
                inst.runOnMainSync{
                    assertEquals(expanded.hits,items().filterIsInstance<SearchRow.Contact>().map{it.hit})
                    assertTrue(items().none{it is SearchRow.Web||it===SearchRow.EmbeddedAction})
                    field.setText("")
                    field.setText(marker)
                }
                await(30,true)
            }
        }finally{
            check(prefs.edit().apply{
                if(oldMode==null)remove("mode")else putString("mode",oldMode)
                if(oldEnabled==null)remove("enabled")else putBoolean("enabled",oldEnabled)
            }.commit())
        }
    }
}
