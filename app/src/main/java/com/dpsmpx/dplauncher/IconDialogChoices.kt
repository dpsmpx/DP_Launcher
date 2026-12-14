// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

/** UI projections only; never modify preferences or load package resources. */
internal enum class IconChoiceMode{
    INHERIT,SYSTEM,PACK;
    companion object{
        fun from(value:IconOverride?)=when{
            value==null->INHERIT
            value.pack==null->SYSTEM
            else->PACK
        }
    }
}

internal data class IconPackChoices(val ids:List<String>,val names:List<String>,val selectedIndex:Int,val missing:Boolean){
    companion object{
        fun global(packs:List<Pair<String,String>>,systemLabel:String,current:String):IconPackChoices{
            val ids=listOf("")+packs.map{it.first}
            val names=listOf(systemLabel)+packs.map{label(it)}
            val index=ids.indexOf(current)
            return IconPackChoices(ids,names,index,current.isNotEmpty()&&index<0)
        }
        fun label(pack:Pair<String,String>)=pack.second+" ("+pack.first+")"
    }
}

/** Local, bounded dock draft; the caller checks the workspace lock before committing. */
internal class DockSelection(private val ids:List<String>,existing:List<String>){
    private val selected=BooleanArray(ids.size){ids[it] in existing}
    fun checks()=selected.copyOf()
    fun set(index:Int,checked:Boolean):Boolean{
        if(index !in selected.indices)return false
        if(checked&&!selected[index]&&selected.count{it}>=LIMIT)return false
        selected[index]=checked
        return true
    }
    fun wanted()=ids.filterIndexed{index,_->selected[index]}
    companion object{
        const val LIMIT=12
        fun ordered(existing:List<String>,wanted:List<String>)=
            (existing.filter{it in wanted}+wanted).distinct().take(LIMIT)
    }
}
