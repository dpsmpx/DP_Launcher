// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher
import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import com.dpsmpx.dplauncher.core.CatalogActivityGroups
import com.dpsmpx.dplauncher.core.ProfileIdentity
import com.dpsmpx.dplauncher.core.ProfileScanState
import com.dpsmpx.dplauncher.core.ProfileScanSummary
import com.dpsmpx.dplauncher.core.ProfileScanPolicy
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
    internal data class Scan(val apps:Map<String,List<LauncherActivityInfo>>,val authoritativeScopes:Set<String>,val summary:ProfileScanSummary,
        val secondaryStates:Map<UserHandle,ProfileScanState> = emptyMap(),val secondaryScopes:Map<UserHandle,String> = emptyMap())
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
        val pkg=info.componentName.packageName
        if(pkg==context.packageName||id(info)!=expectedId||state(info.user)!=ProfileScanState.READY)return@runCatching false
        if(!launcher.isPackageEnabled(pkg,info.user)||!launcher.isActivityEnabled(info.componentName,info.user))return@runCatching false
        val app=launcher.getApplicationInfo(pkg,0,info.user)
        app.packageName==pkg&&app.enabled&&app.flags and ApplicationInfo.FLAG_SUSPENDED==0&&
            state(info.user)==ProfileScanState.READY&&id(info)==expectedId
    }.getOrDefault(false)
    internal data class ScopeTiming(val scope:String,val queryNs:Long,val groupingNs:Long,val sortNs:Long,val publishNs:Long,
        val aliasPackages:Int,val reusedGroups:Boolean)
    internal fun scan(include:Boolean,observe:((ScopeTiming)->Unit)?=null):Scan{
        fun now()=if(observe!=null)android.os.SystemClock.elapsedRealtimeNanos()else 0L
        val own=Process.myUserHandle()
        val ownPackage=context.packageName
        val result=if(include)runCatching{launcher.profiles} else Result.success(emptyList<UserHandle>())
        val profiles=result.getOrDefault(emptyList()).toSet()
        var personal=ProfileScanState.UNAVAILABLE
        val secondary=linkedMapOf<UserHandle,ProfileScanState>()
        val secondaryScopes=linkedMapOf<UserHandle,String>()
        fun report(user:UserHandle,state:ProfileScanState){if(user==own)personal=state else secondary[user]=state}
        var found:LinkedHashMap<String,List<LauncherActivityInfo>>?=null
        val authoritative=linkedSetOf<String>()
        for(user in linkedSetOf(own).apply{addAll(profiles)}){
            val scope=scope(user)
            if(scope==null){report(user,ProfileScanState.UNAVAILABLE);continue}
            if(user!=own)secondaryScopes[user]=scope
            // Reuse the enumeration snapshot within this scan. Launches still recheck
            // live profile membership, quiet mode, unlock and component availability.
            val state=scanState(user,user==own||user in profiles)
            if(state!=ProfileScanState.READY){report(user,state);continue}
            val queryStart=now()
            val list=runCatching{launcher.getActivityList(null,user)}.getOrNull()
            val queryEnd=now()
            if(list==null){report(user,ProfileScanState.UNAVAILABLE);continue}
            val grouped=CatalogActivityGroups<LauncherActivityInfo>(list.size)
            var foreign=false
            for(info in list){
                check(!Thread.currentThread().isInterrupted)
                if(info.user!=user){foreign=true;break}
                val pkg=info.componentName.packageName
                if(pkg==ownPackage)continue
                grouped.add(scope+pkg,info)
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
            val completed=grouped.finish{it.componentName.className}
            val sortEnd=now()
            // Empty results are not proof of mass uninstall.
            if(list.isNotEmpty())authoritative.add(scope)
            // The first validated scope already owns an ordered map. Later
            // scopes are disjoint and can be appended before publication.
            val accumulated=found
            if(accumulated==null)found=completed else accumulated.putAll(completed)
            if(observe!=null)observe(ScopeTiming(scope,queryEnd-queryStart,groupingEnd-queryEnd,sortEnd-sortStart,now()-sortEnd,
                grouped.aliasPackages,completed===found))
        }
        return revalidateSecondary(Scan(found ?: emptyMap(),authoritative,ProfileScanSummary(personal,include,result.isFailure,secondary.values.toList()),
            secondary.toMap(),secondaryScopes.toMap()))
    }

    /** Recheck once per ready secondary profile, never once per application.
     * Also called on the catalog worker after metadata/usage work, just before publication.
     * A failed or changed membership must revoke both visible data and uninstall authority.
     */
    internal fun revalidateSecondary(scan:Scan):Scan{
        if(scan.secondaryStates.values.none{ProfileScanPolicy.isReady(it)})return scan
        check(!Thread.currentThread().isInterrupted)
        val membership=runCatching{launcher.profiles.toSet()}
        val visible=membership.getOrDefault(emptySet())
        val states=scan.secondaryStates.toMutableMap()
        val rejected=linkedSetOf<String>()
        for((user,before) in scan.secondaryStates){
            if(!ProfileScanPolicy.isReady(before))continue
            check(!Thread.currentThread().isInterrupted)
            val oldScope=scan.secondaryScopes[user]
            val live=scanState(user,user in visible)
            val after=ProfileScanPolicy.revalidated(before,live,oldScope,if(live==ProfileScanState.READY)scope(user) else null)
            states[user]=after
            if(!ProfileScanPolicy.isReady(after)&&oldScope!=null)rejected.add(oldScope)
        }
        if(rejected.isEmpty()&&states==scan.secondaryStates&&membership.isSuccess)return scan
        return scan.copy(apps=ProfileScanPolicy.withoutScopes(scan.apps,rejected),
            authoritativeScopes=scan.authoritativeScopes-rejected,
            summary=scan.summary.copy(enumerationFailed=scan.summary.enumerationFailed||membership.isFailure,secondary=states.values.toList()),
            secondaryStates=states)
    }
}
