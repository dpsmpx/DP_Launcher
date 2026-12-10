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
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

internal object NavigationSettings{
    fun show(activity:Activity){
        val prefs=NavigationPrefs.prefs(activity)
        val dp=(activity.resources.displayMetrics.density*12).toInt()
        val panel=LinearLayout(activity).apply{orientation=LinearLayout.VERTICAL;setPadding(dp,dp,dp,dp)}
        fun text(id:Int)=TextView(activity).apply{setText(id);panel.addView(this)}
        fun button(id:Int,action:()->Unit){panel.addView(Button(activity).apply{setText(id);isAllCaps=false;setOnClickListener{action()}})}
        fun toggle(id:Int,key:String,default:Boolean){
            panel.addView(Switch(activity).apply{
                setText(id);isChecked=prefs.getBoolean(key,default)
                setOnCheckedChangeListener{_,checked->prefs.edit().putBoolean(key,checked).apply()}
            })
        }
        fun open(vararg actions:String){
            for(action in actions)if(runCatching{activity.startActivity(Intent(action))}.isSuccess)return
            Toast.makeText(activity,R.string.nav_settings_unavailable,Toast.LENGTH_LONG).show()
        }
        fun choice(title:Int,key:String,values:IntArray,default:Int,unit:String="dp"){
            button(title){
                AlertDialog.Builder(activity).setTitle(title).setSingleChoiceItems(
                    values.map{"$it $unit"}.toTypedArray(),values.indexOf(prefs.getInt(key,default))){dialog,i->
                    prefs.edit().putInt(key,values[i]).apply();dialog.dismiss()
                }.show()
            }
        }
        text(R.string.nav_intro)
        fun statusId()=if(NavigationGestureService.active)R.string.nav_active else if(NavigationGestureService.connected)R.string.nav_connected else R.string.nav_disconnected
        val status=text(statusId())
        var syncing=false
        val enabled=Switch(activity).apply{
            setText(R.string.nav_enable)
            isChecked=NavigationPrefs.enabled(activity)
            setOnCheckedChangeListener{_,checked->if(!syncing)NavigationPrefs.setEnabled(activity,checked)}
        }
        panel.addView(enabled)
        button(R.string.nav_accessibility){open(Settings.ACTION_ACCESSIBILITY_SETTINGS)}
        text(R.string.nav_manual)
        button(R.string.nav_system_settings){open("com.android.settings.NAVIGATION_MODE_SETTINGS", "android.settings.GESTURE_NAVIGATION_SETTINGS",Settings.ACTION_SETTINGS)}
        text(R.string.nav_left_zone)
        choice(R.string.nav_edge_width,"edgeDp",intArrayOf(8,14,18,24),14)
        choice(R.string.nav_zone_height,"leftHeight",intArrayOf(40,50,68,80),68,"%")
        choice(R.string.nav_distance,"thresholdDp",intArrayOf(32,44,56,64),44)
        text(R.string.nav_right_zone)
        choice(R.string.nav_edge_width,"rightEdgeDp",intArrayOf(8,14,18,24),NavigationPrefs.width(activity))
        choice(R.string.nav_zone_height,"rightHeight",intArrayOf(40,50,68,80),68,"%")
        choice(R.string.nav_distance,"rightDistance",intArrayOf(32,44,56,64),NavigationPrefs.threshold(activity))
        fun area(title:Int,prefix:String,width:Int){
            text(title)
            choice(R.string.nav_bottom_width,prefix+"Width",intArrayOf(120,180,240,280,320,400,480,600),width)
            choice(R.string.nav_bottom_height,prefix+"Height",intArrayOf(20,28,40,56,80),40)
            choice(R.string.nav_distance,prefix+"Distance",intArrayOf(24,32,44,56,64,80,100),NavigationPrefs.threshold(activity))
        }
        area(R.string.nav_home_zone,"home",320)
        area(R.string.nav_recents_zone,"recents",280)
        choice(R.string.nav_hold,"holdMs",intArrayOf(200,250,300,400,500,600),300,"ms")
        toggle(R.string.nav_carousel_enable,"carouselEnabled",false)
        text(R.string.nav_carousel_help)
        button(R.string.nav_usage_access){open(Settings.ACTION_USAGE_ACCESS_SETTINGS)}
        area(R.string.nav_carousel_zone,"carousel",320)
        toggle(R.string.nav_indicator,"indicator",true)
        toggle(R.string.nav_visual_feedback,"feedback",true)
        toggle(R.string.nav_haptic,"haptic",true)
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
                val requested=NavigationPrefs.enabled(activity)
                if(enabled.isChecked!=requested){
                    syncing=true
                    try{enabled.isChecked=requested}finally{syncing=false}
                }
                handler.postDelayed(this,500)
            }
        }
        dialog.setOnDismissListener{handler.removeCallbacks(update)}
        dialog.show();handler.post(update)
    }
}
