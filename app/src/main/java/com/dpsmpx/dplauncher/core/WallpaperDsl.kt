// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import kotlin.math.sin

enum class SceneShape { CIRCLE, RECT, ELLIPSE }
data class ScenePrimitive(val shape:SceneShape,val x:Float,val y:Float,val w:Float,val h:Float,
                          val color:Int,val dx:Float,val dy:Float,val period:Float){
    fun offset(seconds:Double):Float=sin(seconds*2.0*Math.PI/period).toFloat()
}
data class WallpaperScene(val startColor:Int,val endColor:Int,val shapes:List<ScenePrimitive>){
    val animated get()=shapes.any{it.dx!=0f||it.dy!=0f}
}
object WallpaperDsl{
    const val MAX_CHARS=8192
    const val MAX_SHAPES=24
    const val EXAMPLE="DPW 1\nbackground #07182e #19475b\ncircle 0.3 0.4 0.12 #664edce2 0.12 0.05 8\nrect 0.7 0.65 0.24 0.18 #99748cf5 -0.10 0.08 12"
    private val spaces=Regex("[ \\t]+")
    private val hex=Regex("#(?:[0-9a-fA-F]{6}|[0-9a-fA-F]{8})")
    private val decimal=Regex("[+-]?(?:[0-9]{1,3}(?:\\.[0-9]{1,6})?|\\.[0-9]{1,6})")
    fun parse(source:String):WallpaperScene{
        require(source.length<=MAX_CHARS){"Source limit"}
        val lines=source.lineSequence().map{it.trim()}.filter{it.isNotEmpty()&&!it.startsWith("//")}.toList()
        require(lines.size in 2..MAX_SHAPES+2&&lines[0]=="DPW 1"){"Header or command limit"}
        val bg=lines[1].split(spaces)
        require(bg.size==3&&bg[0]=="background"){"Expected background"}
        val start=color(bg[1]);val end=color(bg[2])
        require((start ushr 24)==255&&(end ushr 24)==255){"Opaque background required"}
        val shapes=ArrayList<ScenePrimitive>()
        for((index,line) in lines.drop(2).withIndex()){
            try{
                val a=line.split(spaces)
                val circle=a[0]=="circle"
                require(circle||a[0]=="rect"||a[0]=="ellipse")
                val base=if(circle)5 else 6
                require(a.size==base||a.size==base+3)
                val x=num(a[1],0f,1f);val y=num(a[2],0f,1f)
                val w=num(a[3],0.001f,1f);val h=if(circle)w else num(a[4],0.001f,1f)
                val c=color(a[base-1])
                val dx=if(a.size>base)num(a[base],-1f,1f) else 0f
                val dy=if(a.size>base)num(a[base+1],-1f,1f) else 0f
                val period=if(a.size>base)num(a[base+2],1f,120f) else 1f
                shapes.add(ScenePrimitive(when(a[0]){"circle"->SceneShape.CIRCLE;"ellipse"->SceneShape.ELLIPSE;else->SceneShape.RECT},x,y,w,h,c,dx,dy,period))
            }catch(e:IllegalArgumentException){throw IllegalArgumentException("Invalid command "+(index+3),e)}
        }
        return WallpaperScene(start,end,shapes.toList())
    }
    private fun color(s:String):Int{
        require(hex.matches(s))
        val v=s.substring(1).toLong(16)
        return (if(s.length==7)v or 0xff000000L else v).toInt()
    }
    private fun num(s:String,min:Float,max:Float):Float{
        require(decimal.matches(s))
        return s.toFloat().also{require(it.isFinite()&&it in min..max)}
    }
}
