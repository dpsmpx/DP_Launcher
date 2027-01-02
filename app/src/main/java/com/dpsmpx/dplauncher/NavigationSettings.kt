// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.provider.Settings
import android.os.Handler
import android.os.Looper
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.view.Gravity
import android.view.View
import com.dpsmpx.dplauncher.core.NavEdge
import com.dpsmpx.dplauncher.core.BottomMode
import com.dpsmpx.dplauncher.core.SideMode
import com.dpsmpx.dplauncher.core.NavigationTuning

internal object NavigationSettings{
    fun show(activity:Activity){
        val prefs=NavigationPrefs.prefs(activity)
        val material=DpMaterial(activity)
        val dp=material.dp(12)
        val panel=material.column().apply{
            setPadding(dp,dp,dp,dp)
            setBackgroundColor(material.colors.surface)
        }
        var target=panel
        fun text(id:Int)=material.text(DpMaterial.Type.SUPPORT,material.colors.secondaryText).apply{
            setText(id)
            setPaddingRelative(dp/2,dp/2,dp/2,dp/2)
            target.addView(this,material.fullWidth())
        }
        fun heading(id:Int){target.addView(material.section(activity.getString(id)))}
        fun group(build:()->Unit):LinearLayout{
            val previous=target
            val section=if(previous===panel)material.card() else material.column()
            previous.addView(section);target=section
            try{build()}finally{target=previous}
            return section
        }
        fun button(id:Int,action:()->Unit){
            target.addView(material.button().apply{setText(id);setOnClickListener{action()}},material.fullWidth(6))
        }
        fun toggle(id:Int,key:String,default:Boolean){
            target.addView(material.toggle().apply{
                setText(id);isChecked=prefs.getBoolean(key,default)
                setOnCheckedChangeListener{_,checked->prefs.edit().putBoolean(key,checked).apply()}
            })
        }
        fun open(vararg actions:String){
            for(action in actions)if(runCatching{activity.startActivity(Intent(action))}.isSuccess)return
            Toast.makeText(activity,R.string.nav_settings_unavailable,Toast.LENGTH_LONG).show()
        }
        val tuningRefresh=mutableListOf<()->Unit>()
        fun choice(title:Int,key:String,values:IntArray,default:()->Int,unit:String="dp"){
            val control=material.button(DpMaterial.Action.ROW)
            fun current()=prefs.getInt(key,default()).coerceIn(values.first(),values.last())
            fun update(){val value=activity.getString(R.string.nav_setting_value,activity.getString(title),"${current()} $unit");if(control.text.toString()!=value)control.text=value}
            tuningRefresh.add(::update);update()
            control.setOnClickListener{
                AlertDialog.Builder(activity).setTitle(title).setSingleChoiceItems(
                    values.map{"$it $unit"}.toTypedArray(),values.indexOf(current())){dialog,i->
                    prefs.edit().putInt(key,values[i]).apply();dialog.dismiss()
                    tuningRefresh.forEach{it()}
                }.setNegativeButton(android.R.string.cancel,null).show()
            }
            target.addView(control)
        }
        fun sideLabel(mode:SideMode)=activity.getString(when(mode){
            SideMode.BACK->R.string.nav_action_back
            SideMode.HOME->R.string.nav_action_home
            SideMode.RECENTS->R.string.nav_action_recents
            SideMode.OFF->R.string.nav_action_off
        })
        fun bottomLabel(mode:BottomMode)=activity.getString(when(mode){
            BottomMode.SWITCHER->R.string.nav_mode_switcher
            BottomMode.DP->R.string.nav_mode_dp
            BottomMode.HOME->R.string.nav_action_home
            BottomMode.RECENTS->R.string.nav_action_recents
            BottomMode.OFF->R.string.nav_action_off
        })
        val mock=material.card().apply{
            background=material.shape(material.colors.container,20,material.colors.outline)
        }
        val screen=LinearLayout(activity).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
        val stacked=activity.resources.configuration.let { it.fontScale>=1.3f || it.screenWidthDp<400 }
        val left=material.button()
        val right=material.button()
        val bottom=material.button()
        val previewDetails=material.text(DpMaterial.Type.SUPPORT,material.colors.secondaryText).apply{
            gravity=Gravity.CENTER
            setPadding(0,dp,0,dp/2)
        }
        if(stacked){
            mock.addView(left,material.fullWidth(4))
            mock.addView(right,material.fullWidth(4))
        }else{
            screen.addView(left,LinearLayout.LayoutParams(0,-2,1.3f))
            screen.addView(material.text(DpMaterial.Type.SUPPORT).apply{
                setText(R.string.nav_preview_screen)
                gravity=Gravity.CENTER
                setPadding(4,dp*3,4,dp*3)
            },LinearLayout.LayoutParams(0,-2,1f))
            screen.addView(right,LinearLayout.LayoutParams(0,-2,1.3f))
            mock.addView(screen,material.fullWidth())
        }
        mock.addView(bottom,material.fullWidth(4))
        mock.addView(previewDetails,material.fullWidth())
        fun updateMock(){
            val profile=NavigationPrefs.profile(activity)
            fun label(control:Button,value:String){if(control.text.toString()!=value)control.text=value}
            label(left,activity.getString(R.string.nav_preview_left,sideLabel(profile.left)))
            label(right,activity.getString(R.string.nav_preview_right,sideLabel(profile.right)))
            label(bottom,activity.getString(R.string.nav_preview_bottom,bottomLabel(profile.bottom)))
            val leftWidth=NavigationPrefs.width(activity)
            val rightWidth=NavigationTuning.width(prefs.getInt("rightEdgeDp",leftWidth))
            val bottomHeight=when(profile.bottom){
                BottomMode.DP->maxOf(prefs.getInt("homeHeight",40),prefs.getInt("recentsHeight",40),if(prefs.getBoolean("carouselEnabled",false))prefs.getInt("carouselHeight",40) else 0)
                BottomMode.SWITCHER->maxOf(prefs.getInt("homeHeight",40),prefs.getInt("recentsHeight",40))
                BottomMode.HOME->prefs.getInt("homeHeight",40)
                BottomMode.RECENTS->prefs.getInt("recentsHeight",40)
                BottomMode.OFF->0
            }
            val dimensions=activity.getString(R.string.nav_preview_dimensions,if(profile.left==SideMode.OFF)0 else leftWidth,
                if(profile.right==SideMode.OFF)0 else rightWidth,if(bottomHeight==0)0 else NavigationTuning.bottomHeight(bottomHeight))
            if(previewDetails.text.toString()!=dimensions)previewDetails.text=dimensions
        }
        fun chooseSide(key:String,title:Int){
            val values=SideMode.entries
            AlertDialog.Builder(activity).setTitle(title).setSingleChoiceItems(
                values.map(::sideLabel).toTypedArray(),values.indexOf(SideMode.fromStored(prefs.getString(key,null)))){d,i->
                prefs.edit().putString(key,values[i].name).apply();d.dismiss();updateMock()
            }.setNegativeButton(android.R.string.cancel,null).show()
        }
        fun chooseBottom(){
            val values=BottomMode.entries
            AlertDialog.Builder(activity).setTitle(R.string.nav_bottom_mode).setSingleChoiceItems(
                values.map(::bottomLabel).toTypedArray(),values.indexOf(NavigationPrefs.profile(activity).bottom)){d,i->
                prefs.edit().putString("bottomMode",values[i].name).apply();d.dismiss();updateMock()
            }.setNegativeButton(android.R.string.cancel,null).show()
        }
        left.setOnClickListener{chooseSide("leftAction",R.string.nav_preview_left_title)}
        right.setOnClickListener{chooseSide("rightAction",R.string.nav_preview_right_title)}
        bottom.setOnClickListener{chooseBottom()}
        updateMock()
        text(R.string.nav_intro)
        fun statusId()=NavigationStatusLabels.full(NavigationGestureService.availability())
        val status=text(statusId()).apply{
            material.type(this,DpMaterial.Type.LABEL,material.colors.onTonal)
            background=material.shape(material.colors.tonal,16)
            setPadding(dp,dp,dp,dp)
        }
        text(R.string.nav_exploration_help)
        var syncing=false
        val enabled=material.toggle().apply{
            setText(R.string.nav_enable)
            isChecked=NavigationPrefs.enabled(activity)
            setOnCheckedChangeListener{_,checked->if(!syncing)NavigationPrefs.setEnabled(activity,checked)}
        }
        panel.addView(enabled)
        heading(R.string.nav_visual_setup)
        panel.addView(mock,LinearLayout.LayoutParams(-1,-2))
        text(R.string.nav_modes_help)
        button(R.string.nav_accessibility){open(Settings.ACTION_ACCESSIBILITY_SETTINGS)}
        text(R.string.nav_manual)
        toggle(R.string.nav_hide_home_bar,"hideHomeSystemBar",true)
        text(R.string.nav_hide_home_bar_help)
        val systemMode=text(R.string.nav_system_mode_unknown)
        fun updateSystemMode(){
            val label=when(NavigationSystemMode.read(activity)){
                0->R.string.nav_system_mode_buttons
                1->R.string.nav_system_mode_two
                2->R.string.nav_system_mode_gestures
                else->R.string.nav_system_mode_unknown
            }
            val value=activity.getString(label)
            if(systemMode.text.toString()!=value)systemMode.text=value
        }
        updateSystemMode()
        button(R.string.nav_system_settings){open("com.android.settings.NAVIGATION_MODE_SETTINGS", "android.settings.GESTURE_NAVIGATION_SETTINGS",Settings.ACTION_SETTINGS)}
        val leftControls=group{
            heading(R.string.nav_preview_left_title)
            choice(R.string.nav_edge_width,"edgeDp",NavigationTuning.widths,{14})
            choice(R.string.nav_zone_height,"leftHeight",NavigationTuning.sideHeights,{68},"%")
            choice(R.string.nav_distance,"thresholdDp",NavigationTuning.sideDistances,{44})
        }
        val rightControls=group{
            heading(R.string.nav_preview_right_title)
            choice(R.string.nav_edge_width,"rightEdgeDp",NavigationTuning.widths,{NavigationPrefs.width(activity)})
            choice(R.string.nav_zone_height,"rightHeight",NavigationTuning.sideHeights,{68},"%")
            choice(R.string.nav_distance,"rightDistance",NavigationTuning.sideDistances,{NavigationPrefs.threshold(activity)})
        }
        val bottomIntro=text(R.string.nav_full_width)
        fun area(title:Int,prefix:String)=group{
            heading(title)
            choice(R.string.nav_bottom_height,prefix+"Height",NavigationTuning.bottomHeights,{40})
            choice(R.string.nav_distance,prefix+"Distance",NavigationTuning.bottomDistances,{NavigationPrefs.threshold(activity)})
        }
        val homeControls=group{
            area(R.string.nav_home_zone,"home")
            toggle(R.string.nav_quick_home,"quickHome",false)
            text(R.string.nav_quick_home_help)
            text(if(activity.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE))
                R.string.nav_home_pip else R.string.nav_home_no_pip)
        }
        val recentsControls=area(R.string.nav_recents_zone,"recents")
        lateinit var usageStatus:TextView
        lateinit var legacyControls:LinearLayout
        lateinit var switcherHelp:TextView
        lateinit var rootControls:LinearLayout
        lateinit var usageControls:LinearLayout
        lateinit var rootButton:Button
        var probe:Thread?=null
        fun rootEnabled()=prefs.getBoolean(NavigationSu.ENABLED,false)
        fun updateRoot(){
            val label=activity.getString(when{
                probe!=null->R.string.nav_root_checking
                rootEnabled()->R.string.nav_root_disable
                else->R.string.nav_root_enable
            })
            if(rootButton.text!=label)rootButton.text=label
            rootButton.isEnabled=probe==null
        }
        fun checkRoot(){
            if(probe!=null||!rootButton.isAttachedToWindow)return
            val main=Handler(Looper.getMainLooper())
            val thread=Thread({
                val caller=Thread.currentThread()
                val ok=runCatching{
                    val dump=NavigationSu.execute(com.dpsmpx.dplauncher.core.TaskCommand.Recents,
                        { !caller.isInterrupted },probe=true)
                    dump!=null&&com.dpsmpx.dplauncher.core.NavigationTasks.parse(dump,android.os.Process.myUid()/100000)!=null
                }.getOrDefault(false)
                main.post{
                    if(probe!==caller)return@post
                    probe=null
                    if(!rootButton.isAttachedToWindow||activity.isDestroyed||activity.isFinishing)return@post
                    if(ok&&NavigationPrefs.profile(activity).bottom==BottomMode.SWITCHER)
                        prefs.edit().putBoolean(NavigationSu.ENABLED,true).apply()
                    else Toast.makeText(activity,R.string.nav_root_failed,Toast.LENGTH_LONG).show()
                    updateRoot()
                }
            },"DP-root-check")
            probe=thread
            updateRoot()
            thread.start()
        }
        val advancedControls=group{
            choice(R.string.nav_hold,"holdMs",NavigationTuning.holdTimes,{300},"ms")
            legacyControls=group{
                toggle(R.string.nav_carousel_enable,"carouselEnabled",false)
                text(R.string.nav_carousel_help)
            }
            switcherHelp=text(R.string.nav_switcher_help)
            rootControls=group{
                text(R.string.nav_root_help)
                rootButton=material.button().apply{
                    isAllCaps=false
                    filterTouchesWhenObscured=true
                    setOnClickListener{
                        if(rootEnabled()){
                            prefs.edit().remove(NavigationSu.ENABLED).apply()
                            updateRoot()
                        }else AlertDialog.Builder(activity).setTitle(R.string.nav_root_enable)
                            .setMessage(R.string.nav_root_consent)
                            .setPositiveButton(android.R.string.ok){_,_->checkRoot()}
                            .setNegativeButton(android.R.string.cancel,null).show()
                    }
                }
                target.addView(rootButton)
            }
            usageControls=group{
                button(R.string.nav_usage_access){open(Settings.ACTION_USAGE_ACCESS_SETTINGS)}
                usageStatus=text(R.string.nav_usage_missing)
            }
        }
        val carouselControls=area(R.string.nav_carousel_zone,"carousel")
        val actualBounds=text(R.string.nav_bounds_unavailable)
        val usage=SystemUsage(activity)
        fun refreshSections(){
            val profile=NavigationPrefs.profile(activity)
            fun visible(view:View,show:Boolean){val next=if(show)View.VISIBLE else View.GONE;if(view.visibility!=next)view.visibility=next}
            val sections=profile.sections(prefs.getBoolean("carouselEnabled",false))
            visible(leftControls,sections.left)
            visible(rightControls,sections.right)
            visible(bottomIntro,sections.bottom)
            visible(homeControls,sections.home)
            visible(recentsControls,sections.recents)
            visible(advancedControls,sections.advanced)
            val switcher=profile.bottom==BottomMode.SWITCHER
            visible(legacyControls,!switcher)
            visible(switcherHelp,switcher&&!rootEnabled())
            visible(rootControls,switcher)
            visible(usageControls,!switcher||!rootEnabled())
            updateRoot()
            val carousel=sections.carousel
            visible(carouselControls,carousel)
            visible(usageStatus,carousel||switcher)
            if(carousel||switcher){
                val value=activity.getString(if(usage.allowed())R.string.nav_usage_granted else R.string.nav_usage_missing)
                if(usageStatus.text.toString()!=value)usageStatus.text=value
            }
            val bounds=NavigationGestureService.currentZoneBounds()
            val density=activity.resources.displayMetrics.density
            val lines=listOf(NavEdge.LEFT to R.string.nav_preview_left_title,NavEdge.RIGHT to R.string.nav_preview_right_title,NavEdge.BOTTOM to R.string.nav_bottom_mode).mapNotNull{(edge,id)->
                bounds[edge]?.let{activity.getString(R.string.nav_actual_zone,activity.getString(id),(it.width()/density+0.5f).toInt(),(it.height()/density+0.5f).toInt())}
            }
            val value=if(lines.isEmpty())activity.getString(R.string.nav_bounds_unavailable) else activity.getString(R.string.nav_bounds_actual)+"\n"+lines.joinToString("\n")
            if(actualBounds.text.toString()!=value)actualBounds.text=value
        }
        refreshSections()
        text(R.string.nav_tap_help)
        toggle(R.string.nav_indicator,"indicator",true)
        toggle(R.string.nav_visual_feedback,"feedback",true)
        toggle(R.string.nav_haptic,"haptic",true)
        button(R.string.nav_reset_tuning){
            AlertDialog.Builder(activity).setMessage(R.string.nav_reset_tuning_confirm)
                .setPositiveButton(android.R.string.ok){_,_->
                    prefs.edit().apply{NavigationTuning.resetKeys.forEach{remove(it)}}.apply()
                    tuningRefresh.forEach{it()};updateMock()
                }.setNegativeButton(android.R.string.cancel,null).show()
        }
        val replayAvailability=text(R.string.nav_tap_status_disconnected)
        val lastAction=text(R.string.nav_action_not_observed)
        text(R.string.nav_pause_hint)
        val dialog=AlertDialog.Builder(activity).setTitle(R.string.nav_title).setView(ScrollView(activity).apply{addView(panel)})
            .setPositiveButton(android.R.string.ok,null).create()
        // The user can grant/revoke the Android service while this dialog remains open.
        // Update only the visible status, not the controls, and stop polling on dismissal.
        val handler=Handler(Looper.getMainLooper())
        val update=object:Runnable{
            private var last=statusId()
            override fun run(){
                if(!dialog.isShowing||activity.isFinishing||activity.isDestroyed)return
                val next=statusId()
                if(last!=next){status.setText(next);last=next}
                updateMock()
                updateSystemMode()
                tuningRefresh.forEach{it()}
                refreshSections()
                val availability=when{
                    !NavigationGestureService.connected->R.string.nav_tap_status_disconnected
                    NavigationGestureService.availability()==com.dpsmpx.dplauncher.core.NavigationAvailability.TOUCH_EXPLORATION->R.string.nav_tap_status_exploration
                    !NavigationGestureService.active->R.string.nav_tap_status_paused
                    NavigationGestureService.tapAvailable()->R.string.nav_tap_status_ready
                    else->R.string.nav_tap_status_unavailable
                }
                val availabilityText=activity.getString(availability)
                if(replayAvailability.text.toString()!=availabilityText)replayAvailability.text=availabilityText
                val actionId=when(NavigationGestureService.lastAction){
                    com.dpsmpx.dplauncher.core.NavAction.BACK->R.string.nav_action_back
                    com.dpsmpx.dplauncher.core.NavAction.HOME->R.string.nav_action_home
                    com.dpsmpx.dplauncher.core.NavAction.RECENTS->R.string.nav_action_recents
                    else->null
                }
                val actionText=if(!NavigationGestureService.connected||actionId==null)activity.getString(R.string.nav_action_not_observed)
                    else activity.getString(if(NavigationGestureService.lastActionAccepted)R.string.nav_action_accepted else R.string.nav_action_rejected,activity.getString(actionId))
                if(lastAction.text.toString()!=actionText)lastAction.text=actionText
                val requested=NavigationPrefs.enabled(activity)
                if(enabled.isChecked!=requested){
                    syncing=true
                    try{enabled.isChecked=requested}finally{syncing=false}
                }
                handler.postDelayed(this,500)
            }
        }
        dialog.setOnDismissListener{handler.removeCallbacks(update);probe?.interrupt();probe=null}
        dialog.show();handler.post(update)
    }
}
