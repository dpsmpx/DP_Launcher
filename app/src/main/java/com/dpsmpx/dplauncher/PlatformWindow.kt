// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.Activity
import android.graphics.Point
import android.graphics.Rect
import android.os.Build
import android.view.View
import android.view.WindowInsets

/** API 26–29 compatibility. API 30+ keeps the original WindowMetrics/typed-insets path. */
@Suppress("DEPRECATION")
internal object PlatformWindow{
    data class Geometry(val bounds:Rect,val insets:WindowInsets?)
    private fun displayBounds(activity:Activity):Rect{
        val point=Point()
        activity.windowManager.defaultDisplay.getRealSize(point)
        return Rect(0,0,point.x.coerceAtLeast(1),point.y.coerceAtLeast(1))
    }
    fun maximumBounds(activity:Activity):Rect=
        if(Build.VERSION.SDK_INT>=30)Rect(activity.windowManager.maximumWindowMetrics.bounds) else displayBounds(activity)
    fun current(activity:Activity):Geometry{
        if(Build.VERSION.SDK_INT>=30){
            val metrics=activity.windowManager.currentWindowMetrics
            return Geometry(Rect(metrics.bounds),metrics.windowInsets)
        }
        val decor=activity.window.decorView
        val bounds=if(activity.isInMultiWindowMode&&decor.width>0&&decor.height>0)
            Rect(0,0,decor.width,decor.height) else displayBounds(activity)
        return Geometry(bounds,decor.rootWindowInsets)
    }
    /** Change only the icon contrast, retaining gesture/navigation visibility flags. */
    fun barContrast(activity: Activity, lightBackground: Boolean) {
        if (Build.VERSION.SDK_INT >= 30) {
            val mask = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            activity.window.insetsController?.setSystemBarsAppearance(if (lightBackground) mask else 0,mask)
        } else {
            val decor = activity.window.decorView
            val mask = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            val updated = if (lightBackground) decor.systemUiVisibility or mask
                else decor.systemUiVisibility and mask.inv()
            if (updated != decor.systemUiVisibility) decor.systemUiVisibility = updated
        }
    }

    fun prepare(activity:Activity){
        if(Build.VERSION.SDK_INT<30){
            // The root owns bar padding, as on modern Android. Keep other UI flags.
            val decor=activity.window.decorView
            decor.systemUiVisibility=decor.systemUiVisibility or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        }
    }
    private fun dimension(activity:Activity,name:String):Int{
        val id=activity.resources.getIdentifier(name,"dimen","android")
        return if(id==0)0 else activity.resources.getDimensionPixelSize(id).coerceAtLeast(0)
    }
    fun bars(activity:Activity,insets:WindowInsets?,hideStatus:Boolean):Rect{
        if(Build.VERSION.SDK_INT>=30&&insets!=null){
            val type=if(hideStatus)WindowInsets.Type.navigationBars() or WindowInsets.Type.displayCutout()
                else WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
            val b=insets.getInsetsIgnoringVisibility(type)
            return Rect(b.left,b.top,b.right,b.bottom)
        }
        val result=if(insets==null)Rect(0,if(hideStatus)0 else dimension(activity,"status_bar_height"),0,dimension(activity,"navigation_bar_height"))
            else Rect(insets.stableInsetLeft,if(hideStatus)0 else insets.stableInsetTop,insets.stableInsetRight,insets.stableInsetBottom)
        if(Build.VERSION.SDK_INT>=28&&insets!=null){
            insets.displayCutout?.let{cutout->
                result.left=maxOf(result.left,cutout.safeInsetLeft)
                result.top=maxOf(result.top,cutout.safeInsetTop)
                result.right=maxOf(result.right,cutout.safeInsetRight)
                result.bottom=maxOf(result.bottom,cutout.safeInsetBottom)
            }
        }
        return result
    }
    fun gestures(insets:WindowInsets?):Rect{
        if(insets==null)return Rect()
        if(Build.VERSION.SDK_INT>=30){
            val g=insets.getInsets(WindowInsets.Type.systemGestures())
            return Rect(g.left,g.top,g.right,g.bottom)
        }
        if(Build.VERSION.SDK_INT>=29){
            val g=insets.systemGestureInsets
            return Rect(g.left,g.top,g.right,g.bottom)
        }
        // Android 8/9 has no mandatory gesture inset API. Bar/cutout padding still applies.
        return Rect()
    }
    fun keyboardBottom(insets:WindowInsets):Int=
        if(Build.VERSION.SDK_INT>=30)insets.getInsets(WindowInsets.Type.ime()).bottom
        else insets.systemWindowInsetBottom
    fun statusBar(activity:Activity,root:View,hide:Boolean){
        if(Build.VERSION.SDK_INT>=30){
            val controller=root.windowInsetsController ?: return
            if(hide)controller.hide(WindowInsets.Type.statusBars()) else controller.show(WindowInsets.Type.statusBars())
        }else{
            val decor=activity.window.decorView
            val flags=decor.systemUiVisibility
            decor.systemUiVisibility=if(hide)flags or View.SYSTEM_UI_FLAG_FULLSCREEN
                else flags and View.SYSTEM_UI_FLAG_FULLSCREEN.inv()
            root.requestApplyInsets()
        }
    }
}
