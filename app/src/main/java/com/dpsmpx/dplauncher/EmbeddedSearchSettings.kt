// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.content.SharedPreferences
import com.dpsmpx.dplauncher.core.*

/** Existing contact_search preference schema and localized search labels.
 * No network requests or UI lifecycle state; read each edit from SharedPreferences.
 */
internal class EmbeddedSearchSettings(private val context:Context,private val prefs:SharedPreferences){
    fun embeddedEndpoint():String?{
        val value=try{prefs.getString("embeddedWebEndpoint","").orEmpty()}
            catch(_:ClassCastException){return null}
        return EmbeddedSearchPolicy.endpoint(value)
    }
    // Existing users with a configured endpoint keep their search actions on upgrade.
    fun visibleInSearch(endpoint:String?=embeddedEndpoint()):Boolean =
        try{prefs.getBoolean("embeddedWebVisible",endpoint!=null)}
        catch(_:ClassCastException){false}
    fun setVisibleInSearch(visible:Boolean){
        prefs.edit().putBoolean("embeddedWebVisible",visible).apply()
    }
    fun embeddedOptions():EmbeddedSearchOptions{
        val snapshot=prefs.all
        return EmbeddedSearchOptions(
            EmbeddedPeriod.fromStored(snapshot["embeddedWebPeriod"] as? String),
            EmbeddedSafeSearch.fromStored(snapshot["embeddedWebSafeSearch"] as? String),
            EmbeddedCategory.fromStored(snapshot["embeddedWebCategory"] as? String))
    }
    fun embeddedPeriodLabel(period:EmbeddedPeriod)=context.getString(when(period){
        EmbeddedPeriod.ANY->R.string.search_embedded_period_any
        EmbeddedPeriod.DAY->R.string.search_embedded_period_day
        EmbeddedPeriod.MONTH->R.string.search_embedded_period_month
        EmbeddedPeriod.YEAR->R.string.search_embedded_period_year
    })
    fun embeddedSafeLabel(safe:EmbeddedSafeSearch)=context.getString(when(safe){
        EmbeddedSafeSearch.OFF->R.string.search_embedded_safe_off
        EmbeddedSafeSearch.MODERATE->R.string.search_embedded_safe_moderate
        EmbeddedSafeSearch.STRICT->R.string.search_embedded_safe_strict
    })
    fun embeddedCategoryLabel(category:EmbeddedCategory)=context.getString(when(category){
        EmbeddedCategory.GENERAL->R.string.search_embedded_category_general
        EmbeddedCategory.NEWS->R.string.search_embedded_category_news
        EmbeddedCategory.IMAGES->R.string.search_embedded_category_images
        EmbeddedCategory.VIDEOS->R.string.search_embedded_category_videos
        EmbeddedCategory.MUSIC->R.string.search_embedded_category_music
        EmbeddedCategory.SCIENCE->R.string.search_embedded_category_science
        EmbeddedCategory.IT->R.string.search_embedded_category_it
    })
    fun storeEmbeddedOptions(editor:android.content.SharedPreferences.Editor,options:EmbeddedSearchOptions)=editor
        .putString("embeddedWebPeriod",options.period.name)
        .putString("embeddedWebSafeSearch",options.safeSearch.name)
        .putString("embeddedWebCategory",options.category.name)
    fun saveOptions(options:EmbeddedSearchOptions){storeEmbeddedOptions(prefs.edit(),options).apply()}
}
