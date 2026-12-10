// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/** System by default; native per-app languages on API 33+, local context on API 26–32. */
internal object AppLanguage{
    private fun prefs(context:Context)=context.getSharedPreferences("app_language",Context.MODE_PRIVATE)
    val choices=listOf("system","ru","en")
    fun selected(context:Context):String{
        val raw=if(Build.VERSION.SDK_INT>=33)context.getSystemService(LocaleManager::class.java).applicationLocales[0]?.language
            else prefs(context).getString("language",null)
        return raw?.takeIf{it=="ru"||it=="en"} ?: "system"
    }
    fun resolved(context:Context):String=localized(context).getString(R.string.language_code)
    fun localized(context:Context):Context{
        if(Build.VERSION.SDK_INT>=33)return context
        val choice=selected(context)
        val locales=if(choice=="system")Resources.getSystem().configuration.locales else LocaleList(Locale.forLanguageTag(choice))
        if(locales.isEmpty||context.resources.configuration.locales==locales)return context
        val configuration=Configuration(context.resources.configuration)
        configuration.setLocales(locales)
        return context.createConfigurationContext(configuration)
    }
    fun set(context:Context,choice:String){
        require(choice in choices)
        if(Build.VERSION.SDK_INT>=33){
            context.getSystemService(LocaleManager::class.java).applicationLocales=
                if(choice=="system")LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(choice)
        }else prefs(context).edit().putString("language",choice).apply()
    }
    fun text(context:Context,id:Int,vararg args:Any):String=localized(context).getString(id,*args)
}
