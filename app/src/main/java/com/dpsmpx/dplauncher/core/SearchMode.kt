// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** Prefixes are stable commands, independent of the UI language. */
internal enum class SearchMode(val prefix:String){
    FULL("full/"), APPS("apps/"), CONTACTS("contacts/"), WEB("web/"),
    FOLDERS("folders/"), SHORTCUTS("shortcuts/");
    fun allows(kind:Kind)=when(this){
        FULL->true
        APPS->kind==Kind.APP
        CONTACTS->false
        WEB->kind==Kind.WEB
        FOLDERS->kind==Kind.FOLDER
        SHORTCUTS->kind==Kind.PINNED||kind==Kind.WEB
    }
    fun contacts(enabledInFull:Boolean)=this==CONTACTS||(this==FULL&&enabledInFull)
    fun web(enabledInFull:Boolean)=this==WEB||(this==FULL&&enabledInFull)
    companion object{
        fun fromStored(value:String?)=entries.firstOrNull{it.name==value||it.prefix==value} ?: FULL
    }
}

/** Enter follows visible result order, with a pending provider taking precedence over Google. */
internal enum class SearchTarget { LOCAL, CONTACT, WEB, WAIT, NONE }
internal object SearchSubmission{
    fun target(hasLocal:Boolean,hasContact:Boolean,hasWeb:Boolean,contactsPending:Boolean,contactsUnavailable:Boolean=false):SearchTarget=when{
        hasLocal->SearchTarget.LOCAL
        contactsPending->SearchTarget.WAIT
        hasContact->SearchTarget.CONTACT
        hasWeb&&!contactsUnavailable->SearchTarget.WEB
        else->SearchTarget.NONE
    }
}
