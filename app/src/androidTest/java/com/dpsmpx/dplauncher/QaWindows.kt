// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.UiAutomation
import android.view.accessibility.AccessibilityNodeInfo

/** Test-only window inspection; never included in the shipped accessibility service. */
internal object QaWindows{
    fun clickText(automation:UiAutomation,packageName:String,needle:String):Boolean{
        val roots=mutableListOf<AccessibilityNodeInfo>()
        automation.rootInActiveWindow?.let{roots.add(it)}
        for(window in automation.windows){
            try{window.root?.let{roots.add(it)}}finally{window.recycle()}
        }
        try{
            for(root in roots){
                val nodes=root.findAccessibilityNodeInfosByText(needle)
                try{
                    for(node in nodes){
                        if(node.packageName?.toString()!=packageName||node.text?.toString()?.contains(needle)!=true)continue
                        var current:AccessibilityNodeInfo?=node
                        while(current!=null){
                            val child=current
                            if(child.isVisibleToUser&&child.isClickable&&child.performAction(AccessibilityNodeInfo.ACTION_CLICK)){
                                if(child!==node)child.recycle()
                                return true
                            }
                            current=child.parent
                            if(child!==node)child.recycle()
                        }
                    }
                }finally{nodes.forEach{it.recycle()}}
            }
        }finally{roots.forEach{it.recycle()}}
        return false
    }
    /** Only the observed external stock-launcher ANR, never an ANR in DP Launcher.
     * Caller is guarded to a disposable emulator. Recovery is recorded in logcat. */
    fun closeStockLauncherAnr(automation:UiAutomation):Boolean{
        val root=automation.rootInActiveWindow ?: return false
        try{
            if(root.packageName?.toString()!="android")return false
            val titles=root.findAccessibilityNodeInfosByText("Pixel Launcher isn't responding")
            val known=try{titles.any{it.text?.toString()=="Pixel Launcher isn't responding"}}finally{titles.forEach{it.recycle()}}
            if(!known)return false
            if(!clickText(automation,"android","Close app"))return false
            android.util.Log.w("DPQaWindows","Recovered external Pixel Launcher ANR on disposable emulator")
            return true
        }finally{root.recycle()}
    }
}
