// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher
import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import com.dpsmpx.dplauncher.core.ProfileIdentity
import java.util.UUID

/** Only profiles exposed by LauncherApps; no hidden-profile permission. */
class ProfileCatalog(private val context:Context,private val launcher:LauncherApps){
    private val users=context.getSystemService(UserManager::class.java)
    private val namespace:String by lazy{
        val p=context.getSharedPreferences("profile_identity",Context.MODE_PRIVATE)
        p.getString("namespace",null) ?: UUID.randomUUID().toString().also{check(p.edit().putString("namespace",it).commit())}
    }
    data class Scan(val apps:Map<String,List<LauncherActivityInfo>>,val authoritativeScopes:Set<String>)
    fun scope(user:UserHandle):String?{
        if(user==Process.myUserHandle())return ProfileIdentity.PERSONAL
        return runCatching{val serial=users.getSerialNumberForUser(user);if(serial<0)null else ProfileIdentity.scope(namespace,serial)}.getOrNull()
    }
    fun id(info:LauncherActivityInfo):String?=scope(info.user)?.let{it+info.componentName.packageName}
    fun scan(include:Boolean):Scan{
        val own=Process.myUserHandle()
        val profiles=if(include)runCatching{launcher.profiles}.getOrDefault(emptyList())else emptyList()
        val found=linkedMapOf<String,List<LauncherActivityInfo>>()
        val authoritative=linkedSetOf<String>()
        for(user in (listOf(own)+profiles).distinct()){
            val scope=scope(user) ?: continue
            if(user!=own&&!runCatching{!users.isQuietModeEnabled(user)&&users.isUserUnlocked(user)}.getOrDefault(false))continue
            val list=runCatching{launcher.getActivityList(null,user)}.getOrNull() ?: continue
            val grouped=linkedMapOf<String,MutableList<LauncherActivityInfo>>()
            for(info in list){
                if(info.user!=user)continue
                val pkg=info.componentName.packageName
                if(pkg==context.packageName)continue
                grouped.getOrPut(scope+pkg){ArrayList(1)}.add(info)
            }
            // Avoid intermediate filtered lists, copied groups and singleton sorts.
            for(items in grouped.values)if(items.size>1)items.sortBy{it.componentName.className}
            // Empty results are not proof of mass uninstall.
            if(list.isNotEmpty())authoritative.add(scope)
            found.putAll(grouped)
        }
        return Scan(found,authoritative)
    }
}
