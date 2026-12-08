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
    fun newer(remote:Long,installed:Long)=remote>installed&&remote in 1..Int.MAX_VALUE.toLong()
    fun integer(value:Any?):Long?=when(value){is Int->value.toLong();is Long->value;else->null}
    fun validEtag(value:String)=value.length in 1..512&&value.all{it.code in 32..126}
    fun validCandidate(tag:String,version:String,code:Long,size:Long,digest:String,url:String,installed:Long)=
        tag=="v"+version&&validAsset(url,tag,APK)&&validDigest(digest)&&size in 1..MAX_APK&&newer(code,installed)
    fun fileName(digest:String):String{require(validDigest(digest));return "update-$digest.apk"}
    fun fileDigest(name:String):String?=name.takeIf{it.startsWith("update-")&&it.endsWith(".apk")}
        ?.removePrefix("update-")?.removeSuffix(".apk")?.takeIf(::validDigest)
    fun matches(input:java.io.InputStream,size:Long,digest:String):Boolean{
        if(size !in 1..MAX_APK||!validDigest(digest))return false
        val hash=java.security.MessageDigest.getInstance("SHA-256")
        val buffer=ByteArray(32768);var count=0L
        while(true){
            if(Thread.currentThread().isInterrupted)throw InterruptedException()
            val n=input.read(buffer)
            if(n<0)break
            if(n==0||n>size-count)return false
            count+=n;hash.update(buffer,0,n)
        }
        return count==size&&hash.digest().joinToString(""){String.format(Locale.ROOT,"%02x",it.toInt() and 255)}==digest
    }
    fun sameSigners(installed:Set<String>,archive:Set<String>)=installed.isNotEmpty()&&installed==archive
}
