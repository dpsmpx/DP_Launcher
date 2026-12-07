// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
import java.net.URI
import java.util.Locale
import java.util.UUID
object WebLink {
    fun normalize(input:String):String? {
        val raw=input.trim()
        if(raw.isEmpty()||raw.length>4096||raw.any{it.isWhitespace()||it.isISOControl()})return null
        val candidate=if(raw.contains("://"))raw else "https://"+raw
        return runCatching{
            val u=URI(candidate)
            val scheme=u.scheme?.lowercase(Locale.ROOT)
            if(scheme!="https"&&scheme!="http")return null
            val host=u.host?.lowercase(Locale.ROOT) ?: return null
            if(u.rawUserInfo!=null || u.port !in -1..65535 || host.isBlank())return null
            val port=if(u.port==-1||(scheme=="https"&&u.port==443)||(scheme=="http"&&u.port==80))"" else ":"+u.port
            scheme+"://"+host+port+(u.rawPath?.ifEmpty{"/"} ?: "/")+
                (u.rawQuery?.let{"?"+it} ?: "")+(u.rawFragment?.let{"#"+it} ?: "")
        }.getOrNull()
    }
    fun id(url:String)="web:"+UUID.nameUUIDFromBytes(url.toByteArray(Charsets.UTF_8))
    fun pinnedId(publisher:String,shortcut:String)="pin:"+UUID.nameUUIDFromBytes((publisher+"\u0000"+shortcut).toByteArray(Charsets.UTF_8))
}
