// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import com.dpsmpx.dplauncher.core.MatrixGrid
import com.dpsmpx.dplauncher.core.MatrixFrame
import com.dpsmpx.dplauncher.core.WallpaperConfig
import kotlin.math.*

/** Deterministic complete cells; fit actual raster-size glyph metrics once per viewport. */
internal class MatrixRain{
    private val alphabet=MatrixFrame.ALPHABET.toCharArray()
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{typeface=Typeface.MONOSPACE;textAlign=Paint.Align.CENTER}
    private val glyph=CharArray(1)
    private var frame:MatrixFrame?=null
    private var layout:com.dpsmpx.dplauncher.core.SceneGrid?=null
    private var baseline=0f
    private val bounds=Rect()
    internal fun retainedCells()=frame?.glyphs?.size ?: 0
    fun clear(){frame=null;layout=null;baseline=0f}
    // Design metrics depend only on this renderer's fixed typeface, not viewport.
    private val designMetrics by lazy(LazyThreadSafetyMode.NONE){paint.textSize=100f;measure()}
    private fun measure():Triple<Float,Int,Int>{
        var maxWidth=1f;var maxTop=0;var maxBottom=0
        for(c in alphabet){
            glyph[0]=c;paint.getTextBounds(glyph,0,1,bounds)
            val advance=paint.measureText(glyph,0,1)
            maxWidth=max(maxWidth,2*max(abs(bounds.left-advance/2),abs(bounds.right-advance/2)))
            maxTop=min(maxTop,bounds.top);maxBottom=max(maxBottom,bounds.bottom)
        }
        return Triple(maxWidth,maxTop,maxBottom)
    }
    private fun prepare(w:Int,h:Int,custom:com.dpsmpx.dplauncher.core.SceneGrid?):MatrixFrame{
        frame?.let{if(it.grid.width==w&&it.grid.height==h&&layout==custom)return it}
        layout=custom
        val g=custom?.fit(w,h) ?: MatrixGrid.fit(w,h)
        val cellW=(w/g.columns).toFloat();val cellH=(h/g.rows).toFloat()
        val (width,top,bottom)=designMetrics
        paint.textSize=100f*min(cellW*.92f/width,cellH*.94f/(bottom-top).coerceAtLeast(1))
        // Re-measure hinted glyphs at actual size, not merely scaled design metrics.
        // Leave one raster pixel on each edge when the viewport permits it.
        val safeW=if(cellW>=4)cellW-2 else cellW
        val safeH=if(cellH>=4)cellH-2 else cellH
        repeat(8){
            val (actualWidth,actualTop,actualBottom)=measure()
            val actualHeight=(actualBottom-actualTop).coerceAtLeast(1)
            if(actualWidth<=safeW&&actualHeight<=safeH){
                baseline=-(actualTop+actualBottom)/2f
                return MatrixFrame(g).also{frame=it}
            }
            paint.textSize=(paint.textSize*min(.9f,min(safeW/actualWidth,safeH/actualHeight))).coerceAtLeast(.1f)
        }
        val (_,finalTop,finalBottom)=measure()
        baseline=-(finalTop+finalBottom)/2f
        return MatrixFrame(g).also{frame=it}
    }
    fun draw(canvas:Canvas,config:WallpaperConfig,elapsed:Long,custom:com.dpsmpx.dplauncher.core.SceneGrid?=null,overlay:Boolean=false){
        if(!overlay)canvas.drawColor(Color.BLACK)
        if(config.intensity<=0||canvas.width<=0||canvas.height<=0){clear();return}
        val data=prepare(canvas.width,canvas.height,custom)
        val g=data.grid
        data.update(MatrixFrame.tick(elapsed,config.speed,config.still),config.intensity)
        var lastColor=0
        for(col in 0 until g.columns){
            val x=data.x[col]
            for(row in 0 until g.rows){
                val i=col*g.rows+row
                val color=data.colors[i]
                val alpha=if(overlay)color ushr 8 and 255 else 255
                // Zero-alpha glyphs do not affect the video; black on black is identical.
                if(alpha==0||(!overlay&&color==Color.BLACK))continue
                val argb=(color and 0xffffff) or (alpha shl 24)
                if(argb!=lastColor){paint.color=argb;lastColor=argb}
                canvas.drawText(data.glyphs,i,1,x,data.y[row]+baseline,paint)
            }
        }
    }
}
