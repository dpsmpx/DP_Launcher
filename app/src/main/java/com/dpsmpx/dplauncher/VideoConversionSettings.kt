// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.Activity
import android.app.AlertDialog
import android.widget.*
import com.dpsmpx.dplauncher.core.VideoConversionOptions

/** Configuration dialog and existing preference schema, independent of exporter lifetime. */
internal object VideoConversionSettings{
    fun choose(activity:Activity,selected:(VideoConversionOptions,Pair<Int,Int>)->Unit){
        val screen=PlatformWindow.maximumBounds(activity)
        val pref=activity.getSharedPreferences("videoConversion",Activity.MODE_PRIVATE)
        val current=pref.all
        val content=LinearLayout(activity).apply{orientation=LinearLayout.VERTICAL;setPadding(24,12,24,12)}
        fun chooser(title:Int,items:List<String>,index:Int):Spinner{
            content.addView(TextView(activity).apply{setText(title)})
            return Spinner(activity).apply{
                adapter=ArrayAdapter(activity,android.R.layout.simple_spinner_dropdown_item,items)
                setSelection(index.coerceIn(0,items.lastIndex));content.addView(this)
            }
        }
        val scales=listOf(100,75,50)
        val fps=listOf(10,15,20,24,25,30,50,60)
        val rates=listOf(500,1000,2000,4000,8000,12000)
        val resolution=chooser(R.string.video_conversion_resolution,scales.map{scale->
            val (w,h)=VideoConversionOptions(scale=scale).dimensions(screen.width(),screen.height())
            "$scale% — ${w} × $h"
        },index(current,"scaleIndex",0,scales.lastIndex))
        val frames=chooser(R.string.video_conversion_fps,fps.map{"$it FPS"},index(current,"fpsIndex",5,fps.lastIndex))
        val bitrate=chooser(R.string.video_conversion_bitrate,rates.map{"$it kbps"},index(current,"rateIndex",3,rates.lastIndex))
        val fit=chooser(R.string.video_conversion_fit,listOf(activity.getString(R.string.video_conversion_crop),activity.getString(R.string.video_conversion_letterbox)),index(current,"fitIndex",0,1))
        AlertDialog.Builder(activity).setTitle(R.string.video_conversion_settings).setView(content)
            .setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.wallpaper_video_choose){_,_->
                val opt=VideoConversionOptions(scales[resolution.selectedItemPosition],fps[frames.selectedItemPosition],rates[bitrate.selectedItemPosition],fit.selectedItemPosition==0)
                val dims=opt.dimensions(screen.width(),screen.height())
                pref.edit().putInt("scaleIndex",resolution.selectedItemPosition).putInt("fpsIndex",frames.selectedItemPosition)
                    .putInt("rateIndex",bitrate.selectedItemPosition).putInt("fitIndex",fit.selectedItemPosition)
                    .putInt("width",dims.first).putInt("height",dims.second).apply()
                selected(opt,dims)
            }.show()
    }
    fun saved(activity:Activity):Pair<VideoConversionOptions,Pair<Int,Int>>{
        val p=activity.getSharedPreferences("videoConversion",Activity.MODE_PRIVATE)
        val bounds=PlatformWindow.maximumBounds(activity)
        return restore(p.all,bounds.width(),bounds.height())
    }
    internal fun restore(values:Map<String,*>,screenWidth:Int,screenHeight:Int):Pair<VideoConversionOptions,Pair<Int,Int>>{
        val opt=VideoConversionOptions(listOf(100,75,50)[index(values,"scaleIndex",0,2)],
            listOf(10,15,20,24,25,30,50,60)[index(values,"fpsIndex",5,7)],
            listOf(500,1000,2000,4000,8000,12000)[index(values,"rateIndex",3,5)],index(values,"fitIndex",0,1)==0)
        val stored=((values["width"] as? Int) ?: 0) to ((values["height"] as? Int) ?: 0)
        // Preserve the dimensions explicitly shown before SAF, even after rotation.
        return opt to if(VideoConversionOptions.validDimensions(stored))stored else opt.dimensions(screenWidth,screenHeight)
    }
    private fun index(values:Map<String,*>,key:String,default:Int,max:Int)=
        ((values[key] as? Int) ?: default).coerceIn(0,max)
}
