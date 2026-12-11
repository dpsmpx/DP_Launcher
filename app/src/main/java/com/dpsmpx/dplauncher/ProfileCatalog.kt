// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher
import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import com.dpsmpx.dplauncher.core.ProfileIdentity
import com.dpsmpx.dplauncher.core.ProfileScanState
import com.dpsmpx.dplauncher.core.ProfileScanSummary
import java.util.UUID

/** Shared with the real installed-package regression; include the profile identity. */
internal fun primaryCatalogIconSame(before:List<LauncherActivityInfo>,after:List<LauncherActivityInfo>):Boolean{
    val a=before.firstOrNull() ?: return after.isEmpty()
    val b=after.firstOrNull() ?: return false
    return a.componentName==b.componentName&&a.user==b.user
}

/** Only profiles exposed by LauncherApps; no hidden-profile permission. */
class ProfileCatalog(private val context:Context,private val launcher:LauncherApps){
    private val users=context.getSystemService(UserManager::class.java)
    private val namespace:String by lazy{
        val p=context.getSharedPreferences("profile_identity",Context.MODE_PRIVATE)
        p.getString("namespace",null) ?: UUID.randomUUID().toString().also{check(p.edit().putString("namespace",it).commit())}
    }
    internal data class Scan(val apps:Map<String,List<LauncherActivityInfo>>,val authoritativeScopes:Set<String>,val summary:ProfileScanSummary)
    fun scope(user:UserHandle):String?{
        if(user==Process.myUserHandle())return ProfileIdentity.PERSONAL
        return runCatching{val serial=users.getSerialNumberForUser(user);if(serial<0)null else ProfileIdentity.scope(namespace,serial)}.getOrNull()
    }
    fun id(info:LauncherActivityInfo):String?=scope(info.user)?.let{it+info.componentName.packageName}
    internal fun state(user:UserHandle):ProfileScanState=runCatching{
        val visible=user==Process.myUserHandle()||user in launcher.profiles
        scanState(user,visible)
    }.getOrDefault(ProfileScanState.UNAVAILABLE)
    private fun scanState(user:UserHandle,visible:Boolean):ProfileScanState=runCatching{
        when{
            !visible->ProfileScanState.UNAVAILABLE
            user!=Process.myUserHandle()&&users.isQuietModeEnabled(user)->ProfileScanState.QUIET
            !users.isUserUnlocked(user)->ProfileScanState.LOCKED
            else->ProfileScanState.READY
        }
    }.getOrDefault(ProfileScanState.UNAVAILABLE)
    internal fun launchable(info:LauncherActivityInfo,expectedId:String):Boolean=runCatching{
        id(info)==expectedId&&state(info.user)==ProfileScanState.READY&&launcher.isActivityEnabled(info.componentName,info.user)
    }.getOrDefault(false)
    internal data class ScopeTiming(val scope:String,val queryNs:Long,val groupingNs:Long,val sortNs:Long,val publishNs:Long)
    internal fun scan(include:Boolean,observe:((ScopeTiming)->Unit)?=null):Scan{
        fun now()=if(observe!=null)android.os.SystemClock.elapsedRealtimeNanos()else 0L
        val own=Process.myUserHandle()
        val ownPackage=context.packageName
        val result=if(include)runCatching{launcher.profiles} else Result.success(emptyList<UserHandle>())
        val profiles=result.getOrDefault(emptyList()).toSet()
        var personal=ProfileScanState.UNAVAILABLE
        val secondary=mutableListOf<ProfileScanState>()
        fun report(user:UserHandle,state:ProfileScanState){if(user==own)personal=state else secondary.add(state)}
        val found=linkedMapOf<String,List<LauncherActivityInfo>>()
        val authoritative=linkedSetOf<String>()
        for(user in linkedSetOf(own).apply{addAll(profiles)}){
            val scope=scope(user)
            if(scope==null){report(user,ProfileScanState.UNAVAILABLE);continue}
            // Reuse the enumeration snapshot within this scan. Launches still recheck
            // live profile membership, quiet mode, unlock and component availability.
            val state=scanState(user,user==own||user in profiles)
            if(state!=ProfileScanState.READY){report(user,state);continue}
            val queryStart=now()
            val list=runCatching{launcher.getActivityList(null,user)}.getOrNull()
            val queryEnd=now()
            if(list==null){report(user,ProfileScanState.UNAVAILABLE);continue}
            val grouped=linkedMapOf<String,MutableList<LauncherActivityInfo>>()
            var foreign=false
            for(info in list){
                check(!Thread.currentThread().isInterrupted)
                if(info.user!=user){foreign=true;break}
                val pkg=info.componentName.packageName
                if(pkg==ownPackage)continue
                grouped.getOrPut(scope+pkg){ArrayList(1)}.add(info)
            }
            val groupingEnd=now()
            if(foreign){report(user,ProfileScanState.UNAVAILABLE);continue}
            // Quiet/lock transitions during the platform query must not publish
            // stale profile data. The live launch check is still independent.
            val after=scanState(user,user==own||user in profiles)
            if(after!=ProfileScanState.READY){report(user,after);continue}
            report(user,if(list.isEmpty())ProfileScanState.EMPTY else ProfileScanState.READY)
            // Avoid intermediate filtered lists, copied groups and singleton sorts.
            val sortStart=now()
            for(items in grouped.values)if(items.size>1)items.sortBy{it.componentName.className}
            val sortEnd=now()
            // Empty results are not proof of mass uninstall.
            if(list.isNotEmpty())authoritative.add(scope)
            found.putAll(grouped)
            if(observe!=null)observe(ScopeTiming(scope,queryEnd-queryStart,groupingEnd-queryEnd,sortEnd-sortStart,now()-sortEnd))
        }
        return Scan(found,authoritative,ProfileScanSummary(personal,include,result.isFailure,secondary.toList()))
    }
}
