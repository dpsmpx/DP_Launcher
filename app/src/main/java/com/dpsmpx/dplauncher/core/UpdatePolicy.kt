// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import java.net.URI
import java.util.Locale
object UpdatePolicy {
    const val REPO="dpsmpx/DP_Launcher"
    const val APK="dp-launcher.apk"
    const val META="update.json"
    const val PACKAGE="com.dpsmpx.dplauncher"
    const val MAX_APK=100L*1024*1024
    fun validTag(tag:String)=tag.matches(Regex("v[0-9]+\\.[0-9]+\\.[0-9]+(?:-dev\\.[0-9]+)?"))
    fun validAsset(url:String,tag:String,name:String):Boolean{
        if(!validTag(tag)||name !in listOf(APK,META))return false
        return runCatching{
            val u=URI(url)
            u.scheme=="https"&&u.host=="github.com"&&u.port==-1&&u.rawUserInfo==null&&u.rawQuery==null&&u.rawFragment==null&&
                u.rawPath=="/"+REPO+"/releases/download/"+tag+"/"+name
        }.getOrDefault(false)
    }
    fun allowedRedirect(url:String):Boolean=runCatching{
        val u=URI(url);val host=u.host?.lowercase(Locale.ROOT)
        u.scheme=="https"&&u.rawUserInfo==null&&(u.port==-1||u.port==443)&&
            host in setOf("github.com","api.github.com","release-assets.githubusercontent.com","objects.githubusercontent.com")
    }.getOrDefault(false)
    fun validDigest(s:String)=s.matches(Regex("[a-f0-9]{64}"))
    fun newer(remote:Long,installed:Long)=remote>installed&&remote<=Int.MAX_VALUE
    fun sameSigners(installed:Set<String>,archive:Set<String>)=installed.isNotEmpty()&&installed==archive
}
