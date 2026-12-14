// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.Activity
import android.app.AlertDialog
import android.appwidget.AppWidgetProviderInfo
import android.widget.*
import com.dpsmpx.dplauncher.core.*

/** Activity-scoped presentation only. Binding mutations, placement, refresh and lock policy remain with HOME. */
internal class WidgetDialogs(
    private val activity:Activity,
    private val locked:()->Boolean,
    private val dp:(Int)->Int,
    private val providerLabel:(AppWidgetProviderInfo)->String,
    private val savedProviderName:(Int)->String?
){
    fun menu(bindings:List<WidgetShelf.Binding>,orientation:Orientation,add:()->Unit,health:()->Unit,edit:(Int)->Unit){
        val labels=mutableListOf(activity.getString(R.string.widget_add),activity.getString(R.string.widget_health_title))
        labels.addAll(bindings.map{binding->
            val name=binding.info?.let(providerLabel) ?: WidgetDialogLabels.unavailableName(activity,savedProviderName(binding.record.id),binding.health)
            WidgetDialogLabels.binding(activity,name,binding.record,orientation)
        })
        AlertDialog.Builder(activity).setTitle(R.string.widgets).setItems(labels.toTypedArray()){_,index->
            if(active()){
                when(index){0->add();1->health();else->bindings.getOrNull(index-2)?.let{edit(it.record.id)}}
            }
        }.setNegativeButton(android.R.string.cancel,null).show()
    }

    fun health(bindings:List<WidgetShelf.Binding>,listening:Boolean,refresh:()->Unit){
        val message=activity.getString(R.string.widget_health_count,bindings.count{it.health==WidgetBindingHealth.READY},bindings.size)+
            "\n"+activity.getString(if(listening)R.string.widget_health_listening else R.string.widget_health_not_listening)+
            "\n\n"+bindings.joinToString("\n\n"){binding->
                val name=binding.info?.let(providerLabel) ?: savedProviderName(binding.record.id) ?: activity.getString(R.string.widget_unavailable)
                activity.getString(R.string.widget_health_entry,name,binding.record.id,activity.getString(WidgetDialogLabels.health(binding.health)))
            }
        AlertDialog.Builder(activity).setTitle(R.string.widget_health_title).setMessage(message)
            .setPositiveButton(android.R.string.ok,null)
            .setNeutralButton(R.string.widget_health_refresh){_,_->if(!activity.isDestroyed&&!activity.isFinishing)refresh()}.show()
    }

    fun pickProvider(providers:List<AppWidgetProviderInfo>,choose:(AppWidgetProviderInfo)->Unit){
        val baseLabels=providers.map{providerLabel(it)+" ("+it.provider.packageName+")"}
        val labels=WidgetDialogLabels.disambiguate(baseLabels,providers.map{it.provider.shortClassName})
        val keys=providers.mapIndexed{i,info->WidgetProviderSearch.Item(i,labels[i],info.provider.className)}
        val panel=LinearLayout(activity).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(16),dp(8),dp(16),0)}
        val query=EditText(activity).apply{setSingleLine(true);hint=activity.getString(R.string.widget_search);contentDescription=hint}
        val summary=TextView(activity)
        val results=ListView(activity)
        panel.addView(query);panel.addView(summary);panel.addView(results,LinearLayout.LayoutParams(-1,minOf(dp(280),(activity.resources.displayMetrics.heightPixels*0.36f).toInt()).coerceAtLeast(dp(96))))
        val adapter=ArrayAdapter<String>(activity,android.R.layout.simple_list_item_1,ArrayList<String>())
        results.adapter=adapter
        var shown=emptyList<Int>()
        fun filter(){
            shown=WidgetProviderSearch.filter(keys,query.text.toString())
            adapter.clear();adapter.addAll(shown.map{labels[it]});adapter.notifyDataSetChanged()
            summary.text=activity.getString(R.string.widget_search_count,shown.size,providers.size)
        }
        query.addTextChangedListener(object:android.text.TextWatcher{
            override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){}
            override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){filter()}
            override fun afterTextChanged(s:android.text.Editable?){}
        })
        filter()
        val dialog=AlertDialog.Builder(activity).setTitle(R.string.widget_add).setView(panel).setNegativeButton(android.R.string.cancel,null).create()
        results.setOnItemClickListener{_,_,position,_->
            if(active())shown.getOrNull(position)?.let{index->
                dialog.dismiss();choose(providers[index])
            }
        }
        dialog.show()
    }

    private fun active()=!activity.isDestroyed&&!activity.isFinishing&&!locked()
    fun damagedRecords(){
        AlertDialog.Builder(activity).setTitle(R.string.widgets).setMessage(R.string.widget_records_damaged)
            .setPositiveButton(android.R.string.ok,null).show()
    }
    fun pending(repair:Boolean,confirm:()->Unit){
        AlertDialog.Builder(activity).setTitle(R.string.widgets)
            .setMessage(if(repair)R.string.widget_pending_damaged else R.string.widget_pending)
            .setPositiveButton(if(repair)R.string.widget_pending_reset else R.string.widget_cancel){_,_->if(active())confirm()}
            .setNegativeButton(android.R.string.cancel,null).show()
    }
    fun edit(title:String,actions:List<WidgetEditAction>,choose:(WidgetEditAction)->Unit){
        AlertDialog.Builder(activity).setTitle(title).setItems(actions.map{activity.getString(it.label)}.toTypedArray()){_,index->
            if(active())actions.getOrNull(index)?.let(choose)
        }.setNegativeButton(android.R.string.cancel,null).show()
    }
    fun confirmRemove(confirm:()->Unit){
        AlertDialog.Builder(activity).setMessage(R.string.widget_remove_confirm)
            .setPositiveButton(android.R.string.ok){_,_->if(active())confirm()}
            .setNegativeButton(android.R.string.cancel,null).show()
    }
    fun editWidth(half:Boolean,choose:(Boolean)->Unit){
        val widths=arrayOf(activity.getString(R.string.widget_full_width),activity.getString(R.string.widget_half_width))
        AlertDialog.Builder(activity).setSingleChoiceItems(widths,if(half)1 else 0){dialog,index->
            dialog.dismiss()
            if(active())WidgetEditChoices.widthAt(index)?.let(choose)
        }.setNegativeButton(android.R.string.cancel,null).show()
    }
    fun editHeight(height:Int,choose:(Int)->Unit){
        AlertDialog.Builder(activity).setSingleChoiceItems(WidgetEditChoices.heights.map{"$it dp"}.toTypedArray(),WidgetEditChoices.heights.indexOf(height)){dialog,index->
            dialog.dismiss()
            if(active())WidgetEditChoices.heightAt(index)?.let(choose)
        }.setNegativeButton(android.R.string.cancel,null).show()
    }
    fun recover(provider:String,confirm:()->Unit):AlertDialog=
        AlertDialog.Builder(activity).setTitle(R.string.widget_recover)
            .setMessage(activity.getString(R.string.widget_recover_confirm,provider))
            .setPositiveButton(R.string.widget_recover){_,_->if(active())confirm()}
            .setNegativeButton(android.R.string.cancel,null).show()

    fun chooseWidth(choose:(Boolean)->Unit){
        val widths=arrayOf(activity.getString(R.string.widget_full_width),activity.getString(R.string.widget_half_width))
        AlertDialog.Builder(activity).setTitle(R.string.widget_width).setItems(widths){_,choice->
            if(active())WidgetEditChoices.widthAt(choice)?.let(choose)
        }.setNegativeButton(android.R.string.cancel,null).show()
    }
}
