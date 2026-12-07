// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.*
import com.dpsmpx.dplauncher.core.SolidWallpaper

internal object SolidWallpaperPicker{
    fun show(activity:Activity,initial:Int,custom:Boolean,onApply:(Int)->Unit){
        fun dp(n:Int)=(n*activity.resources.displayMetrics.density+0.5f).toInt()
        val body=LinearLayout(activity).apply{
            orientation=LinearLayout.VERTICAL;setPadding(dp(16),dp(12),dp(16),dp(8))
        }
        val scroll=ScrollView(activity).apply{addView(body)}
        var selected=initial
        val preview=TextView(activity).apply{
            gravity=Gravity.CENTER;textSize=18f
            contentDescription=activity.getString(R.string.wallpaper_preview)
        }
        body.addView(preview,LinearLayout.LayoutParams(-1,dp(88)))
        fun updatePreview(){
            preview.setBackgroundColor(selected)
            preview.setTextColor(if(SolidWallpaper.darkText(selected))Color.BLACK else Color.WHITE)
            preview.text=SolidWallpaper.format(selected)
        }
        updatePreview()
        var hexField:EditText?=null
        if(!custom){
            for(group in SolidWallpaper.defaults.chunked(3)){
                val row=LinearLayout(activity).apply{orientation=LinearLayout.HORIZONTAL}
                for(value in group){
                    val color=SolidWallpaper.parse(value)
                    val button=Button(activity).apply{
                        text=value;textSize=12f;isAllCaps=false
                        setTextColor(if(SolidWallpaper.darkText(color))Color.BLACK else Color.WHITE)
                        background=GradientDrawable().apply{setColor(color);cornerRadius=dp(8).toFloat();setStroke(dp(1),Color.GRAY)}
                        setOnClickListener{selected=color;updatePreview()}
                    }
                    row.addView(button,LinearLayout.LayoutParams(0,dp(56),1f).apply{setMargins(dp(2),dp(4),dp(2),dp(4))})
                }
                body.addView(row,LinearLayout.LayoutParams(-1,-2))
            }
        }else{
            val hsv=FloatArray(3);Color.colorToHSV(selected,hsv)
            val labels=IntArray(3){when(it){0->R.string.wallpaper_hue;1->R.string.wallpaper_saturation;else->R.string.wallpaper_value}}
            val bars=Array(3){SeekBar(activity).apply{max=if(it==0)3599 else 1000;minimumHeight=dp(48)}}
            val strips=Array(3){View(activity).apply{importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO}}
            val captions=Array(3){TextView(activity)}
            val hex=EditText(activity).apply{
                hint="#RRGGBB";isSingleLine=true;inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                filters=arrayOf(InputFilter.LengthFilter(7));setText(SolidWallpaper.format(selected))
                contentDescription=activity.getString(R.string.wallpaper_hex)
            }
            hexField=hex
            var syncing=false
            fun gradient(colors:IntArray)=GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,colors)
            fun updateControls(){
                captions[0].text=activity.getString(labels[0])+" "+(hsv[0]*10).toInt()/10.0+"°"
                captions[1].text=activity.getString(labels[1])+" "+(hsv[1]*100).toInt()+"%"
                captions[2].text=activity.getString(labels[2])+" "+(hsv[2]*100).toInt()+"%"
                strips[0].background=gradient(intArrayOf(Color.RED,Color.YELLOW,Color.GREEN,Color.CYAN,Color.BLUE,Color.MAGENTA,Color.RED))
                strips[1].background=gradient(intArrayOf(Color.HSVToColor(floatArrayOf(hsv[0],0f,hsv[2])),Color.HSVToColor(floatArrayOf(hsv[0],1f,hsv[2]))))
                strips[2].background=gradient(intArrayOf(Color.BLACK,Color.HSVToColor(floatArrayOf(hsv[0],hsv[1],1f))))
                updatePreview()
            }
            fun syncBars(){
                bars[0].progress=(hsv[0]*10).toInt().coerceIn(0,3599)
                bars[1].progress=(hsv[1]*1000).toInt().coerceIn(0,1000)
                bars[2].progress=(hsv[2]*1000).toInt().coerceIn(0,1000)
            }
            syncBars()
            for(i in 0..2){
                body.addView(captions[i]);body.addView(strips[i],LinearLayout.LayoutParams(-1,dp(12)))
                bars[i].contentDescription=activity.getString(labels[i])
                body.addView(bars[i],LinearLayout.LayoutParams(-1,-2))
                bars[i].setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
                    override fun onStartTrackingTouch(bar:SeekBar){}
                    override fun onStopTrackingTouch(bar:SeekBar){}
                    override fun onProgressChanged(bar:SeekBar,progress:Int,fromUser:Boolean){
                        if(syncing||!fromUser)return
                        hsv[i]=progress/(if(i==0)10f else 1000f)
                        selected=Color.HSVToColor(hsv)
                        syncing=true
                        hex.setText(SolidWallpaper.format(selected));hex.error=null
                        syncing=false;updateControls()
                    }
                })
            }
            body.addView(TextView(activity).apply{text=activity.getString(R.string.wallpaper_hex)})
            body.addView(hex,LinearLayout.LayoutParams(-1,-2))
            hex.addTextChangedListener(object:TextWatcher{
                override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){}
                override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){}
                override fun afterTextChanged(s:Editable?){
                    if(syncing)return
                    val color=runCatching{SolidWallpaper.parse(s.toString())}.getOrNull()
                    if(color==null){hex.error=activity.getString(R.string.wallpaper_hex_invalid);return}
                    hex.error=null;selected=color;Color.colorToHSV(color,hsv)
                    syncing=true;syncBars();syncing=false;updateControls()
                }
            })
            updateControls()
        }
        val dialog=AlertDialog.Builder(activity).setTitle(if(custom)R.string.wallpaper_custom_color else R.string.wallpaper_standard_colors)
            .setView(scroll).setNegativeButton(android.R.string.cancel,null)
            .setPositiveButton(R.string.wallpaper_dsl_apply,null).create()
        dialog.setOnShowListener{
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{
                val field=hexField
                if(field!=null){
                    val parsed=runCatching{SolidWallpaper.parse(field.text.toString())}.getOrNull()
                    if(parsed==null){field.error=activity.getString(R.string.wallpaper_hex_invalid);return@setOnClickListener}
                    selected=parsed
                }
                dialog.dismiss();onApply(selected)
            }
        }
        dialog.show()
    }
}
