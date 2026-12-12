// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** Prefixes are stable commands, independent of the UI language. */
internal enum class SearchMode(val prefix:String){
    FULL("full/"), APPS("apps/"), CONTACTS("contacts/"), WEB("web/"),
    SHORTCUTS("shortcuts/");
    fun allows(kind:Kind)=when(this){
        FULL->kind!=Kind.FOLDER
        APPS->kind==Kind.APP
        CONTACTS->false
        WEB->kind==Kind.WEB
        SHORTCUTS->kind==Kind.PINNED||kind==Kind.WEB
    }
    fun contacts(enabledInFull:Boolean)=this==CONTACTS||(this==FULL&&enabledInFull)
    fun web(enabledInFull:Boolean)=this==WEB||(this==FULL&&enabledInFull)
    companion object{
        fun fromStored(value:String?)=entries.firstOrNull{it.name==value||it.prefix==value} ?: FULL
        /** Only known leading commands are consumed; URLs and ordinary slash text are not. */
        fun typedPrefix(value:CharSequence):SearchMode?=entries.firstOrNull{value.startsWith(it.prefix,ignoreCase=true)}
        fun prefixLength(value:CharSequence,mode:SearchMode):Int{
            var end=mode.prefix.length.coerceAtMost(value.length)
            while(end<value.length&&value[end].isWhitespace())end++
            return end
        }
    }
}

/** Persisted source order for full/; explicit modes use the original order. */
internal enum class SearchTarget { LOCAL, CONTACT, WEB, WAIT, NONE }
internal enum class SearchOrder(val sources:List<SearchTarget>){
    LOCAL_CONTACT_WEB(listOf(SearchTarget.LOCAL,SearchTarget.CONTACT,SearchTarget.WEB)),
    LOCAL_WEB_CONTACT(listOf(SearchTarget.LOCAL,SearchTarget.WEB,SearchTarget.CONTACT)),
    CONTACT_LOCAL_WEB(listOf(SearchTarget.CONTACT,SearchTarget.LOCAL,SearchTarget.WEB)),
    CONTACT_WEB_LOCAL(listOf(SearchTarget.CONTACT,SearchTarget.WEB,SearchTarget.LOCAL)),
    WEB_LOCAL_CONTACT(listOf(SearchTarget.WEB,SearchTarget.LOCAL,SearchTarget.CONTACT)),
    WEB_CONTACT_LOCAL(listOf(SearchTarget.WEB,SearchTarget.CONTACT,SearchTarget.LOCAL));
    fun contactsBeforeWeb()=sources.indexOf(SearchTarget.CONTACT)<sources.indexOf(SearchTarget.WEB)
    companion object{fun fromStored(value:String?)=entries.firstOrNull{it.name==value} ?: LOCAL_CONTACT_WEB}
}
/** Enter respects the visible source order; never races a higher-priority pending contact. */
internal object SearchSubmission{
    fun activeContactAction(active:Boolean,permitted:Boolean,visible:Boolean)=active&&permitted&&visible
    fun contactQueryReady(query:String)=query.trim().length>=2
    fun target(hasLocal:Boolean,hasContact:Boolean,hasWeb:Boolean,contactsPending:Boolean,
        contactsUnavailable:Boolean=false,order:SearchOrder=SearchOrder.LOCAL_CONTACT_WEB):SearchTarget{
        for(source in order.sources){
            when(source){
                SearchTarget.LOCAL->if(hasLocal)return source
                SearchTarget.CONTACT->{
                    if(contactsPending)return SearchTarget.WAIT
                    if(hasContact)return source
                }
                SearchTarget.WEB->if(hasWeb&&(!contactsUnavailable||!order.contactsBeforeWeb()))return source
                else->Unit
            }
        }
        return SearchTarget.NONE
    }
}
