// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import java.net.URI
import java.net.URLEncoder

internal data class PhoneHit(val name:String,val number:String)
internal object SearchSources{
    private fun digits(s:String)=s.filter{it in '0'..'9'}
    fun rank(hit:PhoneHit,query:String):Int?{
        val q=SearchMatcher.normalize(query)
        if(q.isBlank())return null
        val name=SearchMatcher.normalize(hit.name)
        val phoneQuery=digits(q)
        val latinQuery=SearchMatcher.latin(q)
        return when{
            name==q->0
            name.startsWith(q)->1
            q in name->2
            latinQuery.isNotBlank()&&SearchMatcher.latin(name).contains(latinQuery)->3
            phoneQuery.length>=2&&q.all{it in "0123456789+()- ."}&&digits(hit.number).contains(phoneQuery)->4
            else->null
        }
    }
    fun dialNumber(number:String):String?{
        val raw=number.trim()
        if(raw.isEmpty()||raw.length>80||raw.any{it !in "0123456789+()- ."})return null
        val digits=digits(raw)
        if(digits.isEmpty()||digits.length>32||raw.count{it=='+'}>1||('+' in raw&&!raw.startsWith('+')))return null
        return (if(raw.startsWith('+'))"+" else "")+digits
    }
    fun google(query:String):String?{
        val q=query.trim()
        if(q.isEmpty()||q.length>2048||q.any{it.isISOControl()})return null
        return "https://www.google.com/search?q="+URLEncoder.encode(q,"UTF-8")
    }
    fun direct(query:String):String?{
        val q=query.trim()
        if(!q.startsWith("http://",true)&&!q.startsWith("https://",true)&&
            !q.substringBefore('/').substringBefore('?').contains('.'))return null
        val url=WebLink.normalize(q) ?: return null
        val host=runCatching{URI(url).host}.getOrNull() ?: return null
        if(!q.contains("://")&&!host.contains('.'))return null
        return url
    }
}
