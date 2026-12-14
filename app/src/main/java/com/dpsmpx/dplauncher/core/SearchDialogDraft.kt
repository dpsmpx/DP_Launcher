// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** UI draft only; never persists hidden results or aliases. */
internal object SearchAliasInput{
    fun parse(raw:String):List<String> = raw.split(',').map{it.trim()}.filter{it.isNotBlank()}.distinct().take(20)
}

internal enum class HiddenResultCategory(val prefix:String){
    ALL(""),APP("app:"),CONTACT("contact:"),HISTORY("history:"),WEB("web:")
}

/** Selection survives filtering; returning a snapshot avoids handing mutable UI state to the caller. */
internal class HiddenResultSelection{
    private val selected=linkedSetOf<String>()
    val size:Int get()=selected.size
    fun contains(key:String)=key in selected
    fun set(key:String,checked:Boolean){if(checked)selected.add(key)else selected.remove(key)}
    fun snapshot():Set<String> = selected.toSet()
}
