// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

internal enum class BottomMode{
    DP, HOME, RECENTS, OFF, SWITCHER;
    companion object{fun fromStored(value:String?)=entries.firstOrNull{it.name==value} ?: DP}
}
internal enum class SideMode(val action:NavAction?){
    BACK(NavAction.BACK), HOME(NavAction.HOME), RECENTS(NavAction.RECENTS), OFF(null);
    companion object{fun fromStored(value:String?)=entries.firstOrNull{it.name==value} ?: BACK}
}
internal data class NavigationProfile(val left:SideMode,val right:SideMode,val bottom:BottomMode){
    fun edges():Set<NavEdge> = buildSet{
        if(left!=SideMode.OFF)add(NavEdge.LEFT)
        if(right!=SideMode.OFF)add(NavEdge.RIGHT)
        if(bottom!=BottomMode.OFF)add(NavEdge.BOTTOM)
    }
    val usesHold get()=bottom==BottomMode.DP||bottom==BottomMode.SWITCHER
    fun sections(carouselEnabled:Boolean)=NavigationSections(left!=SideMode.OFF,right!=SideMode.OFF,
        bottom!=BottomMode.OFF,usesHold||bottom==BottomMode.HOME,
        usesHold||bottom==BottomMode.RECENTS,usesHold,
        bottom==BottomMode.DP&&carouselEnabled)
    fun side(edge:NavEdge)=when(edge){NavEdge.LEFT->left.action;NavEdge.RIGHT->right.action;NavEdge.BOTTOM->null}
    fun bottomZones(home:Boolean,recents:Boolean,carousel:Boolean)=when(bottom){
        BottomMode.DP->BottomZones(home,recents,carousel)
        BottomMode.SWITCHER->BottomZones(home,recents,false)
        BottomMode.HOME->BottomZones(home,false,false)
        BottomMode.RECENTS->BottomZones(recents,false,false)
        BottomMode.OFF->BottomZones(false,false,false)
    }
    fun feedback(state:BottomFeedback)=if(bottom==BottomMode.RECENTS&&state.phase==BottomPhase.HOME)
        state.copy(phase=BottomPhase.RECENTS) else state
}

/** Which tuning controls can affect the selected actions. Values remain stored when hidden. */
internal data class NavigationSections(val left:Boolean,val right:Boolean,val bottom:Boolean,val home:Boolean,
    val recents:Boolean,val advanced:Boolean,val carousel:Boolean)
