// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** Stable keys; game genres intentionally share the single Games folder. */
object FolderSymbols {
    val keys=listOf("generic","unknown","new","archive","games","media","social","maps","news","productivity","art_design","auto_vehicles","beauty","books_reference","business","comics","communication","dating","development","education","entertainment","events","finance","food_drink","health_fitness","house_home","libraries_demo","lifestyle","maps_navigation","medical","music_audio","news_magazines","parenting","personalization","photography","shopping","sports","tools","travel_local","video_players","weather")
    private val genres=setOf("game_action","game_adventure","game_arcade","game_board","game_card","game_casino","game_casual","game_educational","game_music","game_puzzle","game_racing","game_role_playing","game_simulation","game_sports","game_strategy","game_trivia","game_word","game_family")
    private val legacy=mapOf("Games" to "games","Игры" to "games","Media" to "media","Медиа" to "media","Communication" to "social","Общение" to "social","Productivity" to "productivity","Продуктивность" to "productivity","Maps" to "maps","Карты" to "maps","News" to "news","Новости" to "news")
    fun valid(key:String)=key in keys
    fun normalize(key:String):String=when{
        key in genres->"games"
        key in keys->key
        else->legacy[key] ?: "generic"
    }
    fun forFolder(id:String,selected:String?=null):String=selected?.takeIf(::valid) ?: when(id){
        Workspace.NEW->"new"
        Workspace.ARCHIVE->"archive"
        else->if(id.startsWith("category:"))normalize(id.removePrefix("category:"))else "generic"
    }
}
