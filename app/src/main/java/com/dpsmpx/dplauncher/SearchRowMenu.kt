// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import com.dpsmpx.dplauncher.core.Entry
import com.dpsmpx.dplauncher.core.Kind

/** Presentation only. HOME still owns visibility, permissions and mutations. */
internal enum class SearchRowAction(val label:Int){
    HIDE(R.string.search_hide_result), ALIASES(R.string.search_edit_aliases),
    COPY_NUMBER(R.string.search_contact_copy_number), COPY_URL(R.string.search_embedded_copy),
    SAVE_URL(R.string.search_embedded_save)
}
internal data class SearchRowMenu(val title:String,val actions:List<SearchRowAction>){
    companion object{
        fun create(row:SearchRow,appLabel:(Entry)->String,text:(Int)->String):SearchRowMenu?{
            val hide=SearchRowAction.HIDE
            return when(row){
                is SearchRow.App->if(row.entry.kind==Kind.FOLDER)null else
                    SearchRowMenu(appLabel(row.entry),listOf(hide,SearchRowAction.ALIASES))
                is SearchRow.History->SearchRowMenu(row.query,listOf(hide))
                is SearchRow.Contact->SearchRowMenu(row.hit.name,listOf(hide,SearchRowAction.COPY_NUMBER))
                is SearchRow.Web->SearchRowMenu(text(if(row.direct)R.string.search_hidden_url else R.string.search_hidden_web)+": "+row.url,listOf(hide))
                is SearchRow.EmbeddedResult->SearchRowMenu(row.hit.title+": "+row.hit.url,
                    listOf(hide,SearchRowAction.COPY_URL,SearchRowAction.SAVE_URL))
                else->null
            }
        }
    }
}
