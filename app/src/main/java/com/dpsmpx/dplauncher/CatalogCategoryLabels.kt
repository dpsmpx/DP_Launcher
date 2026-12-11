// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.pm.ApplicationInfo

/** Scan-local labels only: never reuse package labels across users or locales. */
internal class CatalogCategoryLabels(private val russian:Boolean,private val text:(Int)->String){
    private val canonical=HashMap<String,Pair<String,String>>()
    private val other=HashMap<OfflineCategory,Pair<String,String>>()
    private fun localized(key:String,id:Int)=canonical.getOrPut(key){key to text(id)}
    fun group(found:OfflineCategory?,fallback:Int):Pair<String,String>?{
        if(found!=null)return when(found.key){
            "games"->localized("games",R.string.games)
            "music_audio","video_players","photography"->localized("media",R.string.media)
            "social","communication"->localized("social",R.string.social)
            "maps_navigation","travel_local"->localized("maps",R.string.maps)
            "news_magazines"->localized("news",R.string.news)
            "productivity"->localized("productivity",R.string.productivity)
            else->other.getOrPut(found){found.key to if(russian)found.ru else found.en}
        }
        return when(fallback){
            ApplicationInfo.CATEGORY_GAME->localized("games",R.string.games)
            ApplicationInfo.CATEGORY_AUDIO,ApplicationInfo.CATEGORY_VIDEO,ApplicationInfo.CATEGORY_IMAGE->localized("media",R.string.media)
            ApplicationInfo.CATEGORY_SOCIAL->localized("social",R.string.social)
            ApplicationInfo.CATEGORY_PRODUCTIVITY->localized("productivity",R.string.productivity)
            ApplicationInfo.CATEGORY_MAPS->localized("maps",R.string.maps)
            ApplicationInfo.CATEGORY_NEWS->localized("news",R.string.news)
            else->null
        }
    }
}
