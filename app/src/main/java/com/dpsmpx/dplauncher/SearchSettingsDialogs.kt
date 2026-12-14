// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.Activity
import android.app.AlertDialog
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.*
import com.dpsmpx.dplauncher.core.*

/** Activity-scoped presentation; preference writes and search lifecycle remain with HOME. */
internal class SearchSettingsDialogs(private val activity:Activity,private val dp:(Int)->Int,private val text:(String)->TextView){
    fun rowMenu(menu:SearchRowMenu,selected:(SearchRowAction)->Unit){
        AlertDialog.Builder(activity).setTitle(menu.title)
            .setItems(menu.actions.map{activity.getString(it.label)}.toTypedArray()){_,index->
                menu.actions.getOrNull(index)?.let(selected)
            }.setNegativeButton(android.R.string.cancel,null).show()
    }
    fun orderLabel(order:SearchOrder)=order.sources.joinToString(" → "){activity.getString(when(it){
        SearchTarget.LOCAL->R.string.search_order_local
        SearchTarget.CONTACT->R.string.search_mode_contacts
        SearchTarget.WEB->R.string.search_mode_web
        else->R.string.search_mode_full
    })}
    fun aliases(initial:List<String>,save:(List<String>)->Unit){
        val edit=EditText(activity).apply{setText(initial.joinToString(", "));hint=activity.getString(R.string.alias_hint)}
        AlertDialog.Builder(activity).setTitle(R.string.aliases).setView(edit)
            .setPositiveButton(android.R.string.ok){_,_->save(SearchAliasInput.parse(edit.text.toString()))}
            .setNegativeButton(android.R.string.cancel,null).show()
    }
    fun chooseOrder(current:SearchOrder,selected:(SearchOrder)->Unit){
        val orders=SearchOrder.entries
        AlertDialog.Builder(activity).setTitle(R.string.search_order_title)
            .setSingleChoiceItems(orders.map(::orderLabel).toTypedArray(),orders.indexOf(current)){d,i->
                d.dismiss();selected(orders[i])
            }.setNegativeButton(android.R.string.cancel,null).show()
    }
    fun chooseEngine(current:WebSearchEngine,selected:(WebSearchEngine)->Unit){
        val engines=WebSearchEngine.entries
        AlertDialog.Builder(activity).setTitle(R.string.search_engine)
            .setSingleChoiceItems(engines.map{it.displayName}.toTypedArray(),engines.indexOf(current)){d,i->
                d.dismiss();selected(engines[i])
            }.setNegativeButton(android.R.string.cancel,null).show()
    }
    private fun categoryLabel(category:HiddenResultCategory)=when(category){
        HiddenResultCategory.ALL->R.string.search_hidden_all_types
        HiddenResultCategory.APP->R.string.search_order_local
        HiddenResultCategory.CONTACT->R.string.search_mode_contacts
        HiddenResultCategory.HISTORY->R.string.search_history
        HiddenResultCategory.WEB->R.string.search_mode_web
    }
    fun hidden(items:Map<String,String>,restore:(Set<String>)->Unit,clear:()->Unit){
        if(items.isEmpty()){
            AlertDialog.Builder(activity).setTitle(R.string.search_hidden_manage).setMessage(R.string.search_hidden_empty)
                .setPositiveButton(android.R.string.ok,null).show();return
        }
        val panel=LinearLayout(activity).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(16),dp(8),dp(16),dp(8))}
        val filter=EditText(activity).apply{hint=activity.getString(R.string.search_hidden_filter);isSingleLine=true}
        val categories=HiddenResultCategory.values()
        val category=Spinner(activity).apply{
            adapter=ArrayAdapter(activity,android.R.layout.simple_spinner_dropdown_item,
                categories.map{activity.getString(categoryLabel(it))})
        }
        val summary=text("")
        val list=ListView(activity).apply{choiceMode=ListView.CHOICE_MODE_MULTIPLE}
        val selected=HiddenResultSelection()
        var visible=emptyList<Map.Entry<String,String>>()
        val adapter=ArrayAdapter<String>(activity,android.R.layout.simple_list_item_multiple_choice,ArrayList<String>())
        list.adapter=adapter
        panel.addView(filter);panel.addView(category);panel.addView(summary)
        panel.addView(list,LinearLayout.LayoutParams(-1,dp(280)))
        fun status(){summary.text=activity.getString(R.string.search_hidden_selection,visible.size,items.size,selected.size)}
        fun refreshList(){
            visible=SearchHidden.filtered(items,filter.text.toString(),categories[category.selectedItemPosition.coerceIn(0,categories.lastIndex)].prefix)
            adapter.clear();adapter.addAll(visible.map{it.value});list.clearChoices()
            visible.forEachIndexed{i,item->list.setItemChecked(i,selected.contains(item.key))}
            status()
        }
        list.setOnItemClickListener{_,_,i,_->visible.getOrNull(i)?.let{selected.set(it.key,list.isItemChecked(i))};status()}
        filter.addTextChangedListener(object:TextWatcher{
            override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){}
            override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){refreshList()}
            override fun afterTextChanged(s:Editable?){}
        })
        category.onItemSelectedListener=object:AdapterView.OnItemSelectedListener{
            override fun onItemSelected(parent:AdapterView<*>?,view:View?,position:Int,id:Long){refreshList()}
            override fun onNothingSelected(parent:AdapterView<*>?){}
        }
        refreshList()
        val dialog=AlertDialog.Builder(activity).setTitle(R.string.search_hidden_manage).setView(panel)
            .setPositiveButton(R.string.search_hidden_restore_selected,null)
            .setNeutralButton(R.string.search_hidden_restore_all){_,_->
                AlertDialog.Builder(activity).setMessage(R.string.search_hidden_restore_confirm)
                    .setPositiveButton(android.R.string.ok){_,_->clear()}
                    .setNegativeButton(android.R.string.cancel,null).show()
            }.setNegativeButton(android.R.string.cancel,null).create()
        dialog.setOnShowListener{
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{
                if(selected.size>0){restore(selected.snapshot());dialog.dismiss()}
            }
        }
        dialog.show()
    }
}
