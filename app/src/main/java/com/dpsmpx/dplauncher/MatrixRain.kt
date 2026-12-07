// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import com.dpsmpx.dplauncher.core.MatrixGrid
import com.dpsmpx.dplauncher.core.WallpaperConfig
import kotlin.math.*

/** Deterministic per-column falling streams. Fixed complete cell partition, no subcell scrolling. */
internal class MatrixRain{
    private val alphabet="0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ@#%+=:".toCharArray()
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{typeface=Typeface.MONOSPACE;textAlign=Paint.Align.CENTER}
    private val glyph=CharArray(1)
    private var grid:MatrixGrid?=null
    private var baseline=0f
    private fun hash(x:Int):Int{
        var v=x;v=(v xor (v ushr 16))*0x45d9f3b;v=(v xor (v ushr 16))*0x45d9f3b
        return (v xor (v ushr 16)) and Int.MAX_VALUE
    }
    private fun prepare(w:Int,h:Int):MatrixGrid{
        grid?.let{if(it.width==w&&it.height==h)return it}
        val g=MatrixGrid.fit(w,h);grid=g
        paint.textSize=100f
        val bounds=Rect()
        var maxWidth=1f
        var maxTop=0;var maxBottom=0
        for(c in alphabet){
            glyph[0]=c;paint.getTextBounds(glyph,0,1,bounds)
            // Center alignment uses the advance, not ink bounds.
            val advance=paint.measureText(glyph,0,1)
            maxWidth=max(maxWidth,2*max(abs(bounds.left-advance/2),abs(bounds.right-advance/2)))
            maxTop=min(maxTop,bounds.top);maxBottom=max(maxBottom,bounds.bottom)
        }
        val cellW=(w/g.columns).toFloat();val cellH=(h/g.rows).toFloat()
        paint.textSize=100f*min(cellW*.92f/maxWidth,cellH*.94f/(maxBottom-maxTop).coerceAtLeast(1))
        baseline=-(maxTop+maxBottom)/2f*paint.textSize/100f
        return g
    }
    fun draw(canvas:Canvas,config:WallpaperConfig,elapsed:Long){
        canvas.drawColor(Color.BLACK)
        if(config.intensity<=0)return
        val g=prepare(canvas.width,canvas.height)
        val tick=if(config.still||config.speed==0)0 else ((elapsed.coerceAtLeast(0)%86_400_000L)*config.speed/100/85).toInt()
        for(col in 0 until g.columns){
            val seed=hash(col+127)
            val length=4+seed%max(1,g.rows/2)
            val cycle=g.rows+length+4+seed%11
            val step=(tick.toLong()*(1+seed%3)/2+seed%cycle)
            val head=(step%cycle).toInt()
            val x=(g.left(col)+g.left(col+1))/2f
            for(row in 0 until g.rows){
                val distance=head-row
                val trail=if(distance in 0 until length)1f-distance.toFloat()/length else 0f
                val green=(if(trail>0f)65+190*trail else 19f).toInt()*config.intensity.coerceIn(0,100)/100
                val red=if(distance==0)green*3/4 else green/14
                val blue=if(distance==0)green*3/4 else green/5
                paint.color=Color.rgb(red,green,blue)
                glyph[0]=alphabet[hash(seed xor (row*7919) xor ((if(trail>0f)step.toInt()/3 else tick/12)*31337))%alphabet.size]
                val y=(g.top(row)+g.top(row+1))/2f+baseline
                canvas.drawText(glyph,0,1,x,y,paint)
            }
        }
    }
}
