// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import com.dpsmpx.dplauncher.core.Entry
import com.dpsmpx.dplauncher.core.PhoneHit
import com.dpsmpx.dplauncher.core.ContactScanResult
import com.dpsmpx.dplauncher.core.ContactResultLimits
import java.util.RandomAccess

internal sealed interface SearchRow{
    data class App(val entry:Entry):SearchRow
    data class History(val query:String):SearchRow
    data class Contact(val hit:PhoneHit):SearchRow
    data class Web(val url:String,val direct:Boolean):SearchRow
    data class EmbeddedResult(val hit:com.dpsmpx.dplauncher.core.EmbeddedWebHit):SearchRow
    data class EmbeddedRefine(val value:com.dpsmpx.dplauncher.core.EmbeddedRefinement):SearchRow
    data class EmbeddedFilters(val options:com.dpsmpx.dplauncher.core.EmbeddedSearchOptions):SearchRow
    object EmbeddedSetup:SearchRow
    data class EmbeddedMore(val retry:Boolean,val page:Int):SearchRow
    object EmbeddedPageEnd:SearchRow
    object EmbeddedAction:SearchRow
    object EmbeddedCancel:SearchRow
    data class EmbeddedStatus(val state:com.dpsmpx.dplauncher.core.EmbeddedSearchSession.State,val page:Boolean=false):SearchRow
    object ContactPermission:SearchRow
    object ContactLoading:SearchRow
    object ContactUnavailable:SearchRow
    object ContactRetry:SearchRow
    object ContactLimited:SearchRow
    object ContactEmpty:SearchRow
    object ContactShort:SearchRow
    data class ContactMore(val nextLimit:Int):SearchRow
    object ContactDisplayLimit:SearchRow
}

/** Read-only projections of owned immutable search results, not a row cache.
 * A broad query retains its entries, not thousands of UI wrapper objects.
 * No contact/network data is cached or persisted here. */
internal object SearchRows{
    private class Local(private val entries:List<Entry>):AbstractList<SearchRow>(),RandomAccess{
        override val size:Int get()=entries.size
        override fun get(index:Int):SearchRow=SearchRow.App(entries[index])
        override fun indexOf(element:SearchRow):Int=if(element is SearchRow.App)entries.indexOf(element.entry)else -1
        override fun lastIndexOf(element:SearchRow):Int=if(element is SearchRow.App)entries.lastIndexOf(element.entry)else -1
        override fun equals(other:Any?):Boolean=when{
            other===this->true
            other is Local->entries===other.entries||entries==other.entries
            else->super.equals(other)
        }
        // Keep standard List hashCode, including equality with a materialized list.
        override fun hashCode():Int=super.hashCode()
    }
    private class Joined(private val groups:List<List<SearchRow>>):AbstractList<SearchRow>(),RandomAccess{
        override val size=groups.sumOf{it.size}
        override fun get(index:Int):SearchRow{
            if(index !in 0 until size)throw IndexOutOfBoundsException("index=$index size=$size")
            var position=index
            for(group in groups){
                if(position<group.size)return group[position]
                position-=group.size
            }
            error("Invalid source projection")
        }
        override fun indexOf(element:SearchRow):Int{
            var offset=0
            for(group in groups){
                val i=group.indexOf(element)
                if(i>=0)return offset+i
                offset+=group.size
            }
            return -1
        }
        override fun lastIndexOf(element:SearchRow):Int{
            var offset=size
            for(i in groups.indices.reversed()){
                val group=groups[i]
                offset-=group.size
                val index=group.lastIndexOf(element)
                if(index>=0)return offset+index
            }
            return -1
        }
        override fun equals(other:Any?):Boolean=when{
            other===this->true
            other is Joined&&groups.size==other.groups.size&&groups.indices.all{groups[it].size==other.groups[it].size}->groups==other.groups
            else->super.equals(other)
        }
        override fun hashCode():Int=super.hashCode()
    }
    /** After an explicit request show the first new visible hit, or the page
     * outcome. The external engine shortcut stays at the end of every page. */
    fun pageTarget(web:List<SearchRow>,previousUrls:Set<String>):SearchRow? =
        web.firstOrNull{it is SearchRow.EmbeddedResult&&it.hit.url !in previousUrls}
            ?: web.firstOrNull{it===SearchRow.EmbeddedPageEnd||it is SearchRow.EmbeddedStatus&&it.page}
            ?: web.firstOrNull{it is SearchRow.EmbeddedStatus}

    /** Status rows never take the place of a dialable contact in Enter handling.
     * Empty/short hints are specific to contacts/ rather than cluttering full/. */
    fun contacts(result:ContactScanResult?,explicit:Boolean,limit:Int=ContactResultLimits.INITIAL):List<SearchRow> = when{
        result==null->listOf(SearchRow.ContactUnavailable,SearchRow.ContactRetry)
        else->buildList{
            for(hit in result.hits)add(SearchRow.Contact(hit))
            if(result.truncated)add(SearchRow.ContactLimited)
            else if(explicit&&result.hits.isEmpty())add(SearchRow.ContactEmpty)
            if(result.moreMatches){
                val next=ContactResultLimits.next(limit)
                if(next!=null)add(SearchRow.ContactMore(next))else add(SearchRow.ContactDisplayLimit)
            }
        }
    }
    fun local(entries:List<Entry>):List<SearchRow> = if(entries.isEmpty())emptyList()else Local(entries)
    fun join(groups:List<List<SearchRow>>):List<SearchRow>{
        val nonempty=groups.filter{it.isNotEmpty()}
        return when(nonempty.size){0->emptyList();1->nonempty[0];else->Joined(nonempty)}
    }
    fun firstLocal(rows:List<SearchRow>):SearchRow.App?{
        if(rows is Local)return rows.firstOrNull() as? SearchRow.App
        return rows.firstNotNullOfOrNull{it as? SearchRow.App}
    }
}
