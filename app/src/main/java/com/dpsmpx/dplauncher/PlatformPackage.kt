// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build

/** Retain exact signer comparison on old platforms; no unverified APK installation. */
@Suppress("DEPRECATION")
internal object PlatformPackage{
    fun signingFlags():Int=if(Build.VERSION.SDK_INT>=28)PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
    fun signatures(info:PackageInfo):Array<out Signature> =
        if(Build.VERSION.SDK_INT>=28)info.signingInfo?.apkContentsSigners.orEmpty() else info.signatures.orEmpty()
    fun versionCode(info:PackageInfo):Long=
        if(Build.VERSION.SDK_INT>=28)info.longVersionCode else info.versionCode.toLong()
    fun installer(manager:PackageManager,pkg:String):String=runCatching{
        if(Build.VERSION.SDK_INT>=30)manager.getInstallSourceInfo(pkg).installingPackageName
        else manager.getInstallerPackageName(pkg)
    }.getOrNull().orEmpty()
}
