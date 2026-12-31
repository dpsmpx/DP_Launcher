// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

enum class SceneShape { CIRCLE, RECT, ELLIPSE, IMAGE }
/** Fixed waveform functions, not an expression interpreter. Input is cycles, output is [-1,1]. */
enum class SceneWave{
    SIN,COS,TRIANGLE,SAW;
    fun evaluate(cycles:Double):Float{
        if(!cycles.isFinite())return 0f
        val p=cycles-floor(cycles)
        return when(this){
            SIN->sin(p*2.0*Math.PI)
            COS->cos(p*2.0*Math.PI)
            TRIANGLE->1.0-4.0*abs(p-0.5)
            SAW->2.0*p-1.0
        }.toFloat().coerceIn(-1f,1f)
    }
}
data class ScenePrimitive(val shape:SceneShape,val x:Float,val y:Float,val w:Float,val h:Float,
                          val color:Int,val dx:Float,val dy:Float,val period:Float,
                          val wave:SceneWave=SceneWave.SIN,val phase:Double=0.0,val yPhase:Double=0.0,val imageSlot:Int?=null,val motionExpression:SceneExpression?=null,val condition:SceneCondition?=null){
    private fun evaluate(cycles:Double)=motionExpression?.motion(cycles) ?: wave.evaluate(cycles)
    fun offset(seconds:Double):Float=evaluate(seconds/period+phase)
    fun offsetY(seconds:Double):Float=if(yPhase==0.0)offset(seconds) else evaluate(seconds/period+phase+yPhase)
}
data class WallpaperScene(val startColor:Int,val endColor:Int,val shapes:List<ScenePrimitive>,val matrix:Boolean=false,val values:List<SceneValue> = emptyList(),val matrixGrid:SceneGrid?=null,val contour:SceneContour?=null){
    val dataSources=(values.map{it.source}.filter{it!=SceneValueSource.TEXT}+values.mapNotNull{it.condition?.source}+shapes.mapNotNull{it.condition?.source}).toSet()
    val animated=matrix||contour?.animated==true||shapes.any{it.dx!=0f||it.dy!=0f}
    val imageSlots=shapes.mapNotNull{it.imageSlot}.toSet()
}
object WallpaperDsl{
    const val MAX_CHARS=8192
    const val MAX_SHAPES=24
    const val MAX_PARTICLES_PER_COMMAND=32
    const val MAX_DRAWABLES=64
    const val MAX_VALUES=8
    const val ISOLINES_EXAMPLE="""DPW 1
background #000000 #000000
// Gradient: colors=#56DAFF,#DE83FF,#FFFFFF mix=(x+y)/2
// Waves: colors=#62FBE2,#966AFF,#FF94B3 mix=.5+.5*sin(x+y-t)
contour noise(x-t*.35,y+t*.15,t+.37) scale=.115 speed=.065 width=.0045 level=0 colors=#FFFFFF"""
    const val MATRIX_EXAMPLE="DPW 1\nbackground #000000 #000000\nmatrix\nvalue time .03 .02 .55 .07 #e0ffe8\nvalue battery .72 .02 .25 .07 #e0ffe8\nvalue date .03 .10 .65 .04 #90ffb0\nvalue notifications .03 .17 .94 .26 #e0ffe8 5"
    const val MATRIX_DATA_EXAMPLE="""DPW 1
background #000000 #000000
matrix
rect .5 .17 .98 .26 #CC001008
rect .5 .43 .98 .24 #BB001008
rect .5 .89 .98 .08 #CC001008
value battery .03 .045 .28 .04 #AAFFBB size=.040 weight=bold template="BAT {value}"
value charging .32 .045 .36 .04 #AAFFBB size=.032 align=center overflow=shrink
value notification_count .69 .045 .28 .04 #AAFFBB size=.035 align=right template="N {value}"
value time_seconds .025 .095 .95 .12 #EEFFEE size=.17 align=center weight=bold overflow=shrink
value date .04 .22 .92 .065 #B8FFD0 size=.065 align=center overflow=shrink format="EEE, dd MMM"
value notifications .045 .32 .91 .22 #D6FFE0 6 size=.032 valign=top overflow=ellipsis
value next_alarm .04 .85 .92 .08 #D6FFE0 size=.045 align=center weight=bold overflow=shrink"""
    const val EXAMPLE="DPW 1\nbackground #07182e #19475b\ncircle 0.3 0.4 0.12 #664edce2 0.12 0.05 8\nrect 0.7 0.65 0.24 0.18 #99748cf5 -0.10 0.08 12"
    const val PARTICLE_EXAMPLE="DPW 1\nbackground #06182e #19475b\nparticles 16 .5 .5 .014 #AA4EDCE2 .35 .28 12\nellipse .5 .5 .18 .12 #88648CF5 .05 0 8 triangle"
    private val spaces=Regex("[ \\t]+")
    private val hex=Regex("#(?:[0-9a-fA-F]{6}|[0-9a-fA-F]{8})")
    private val decimal=Regex("[+-]?(?:[0-9]{1,3}(?:\\.[0-9]{1,6})?|\\.[0-9]{1,6})")
    private val countPattern=Regex("[0-9]{1,2}")
    fun parse(source:String):WallpaperScene{
        require(source.length<=MAX_CHARS){"Source limit"}
        val lines=source.lineSequence().mapIndexed{index,line->index+1 to line.trim()}
            .filter{(_,line)->line.isNotEmpty()&&!line.startsWith("//")}.toList()
        require(lines.size in 2..MAX_SHAPES+2&&lines[0].second=="DPW 1"){"Header or command limit"}
        val bg=lines[1].second.split(spaces)
        require(bg.size==3&&bg[0]=="background"){"Expected background"}
        val start=color(bg[1]);val end=color(bg[2])
        require((start ushr 24)==255&&(end ushr 24)==255){"Opaque background required"}
        val shapes=ArrayList<ScenePrimitive>()
        val values=ArrayList<SceneValue>()
        var contour:SceneContour?=null
        var matrix=false
        var grid:SceneGrid?=null
        var matrixGrid:SceneGrid?=null
        for((lineNumber,line) in lines.drop(2)){
            try{
                val tokens=tokenize(line)
                val condition=if(tokens[0]=="when"){
                    require(tokens.size>=3)
                    SceneCondition.values().firstOrNull{it.name.lowercase(java.util.Locale.ROOT)==tokens[1]} ?: throw IllegalArgumentException("Unknown condition")
                }else null
                val body=if(condition!=null)tokens.drop(2) else tokens
                val snap=body[0]=="snap"
                val a=if(snap)body.drop(1) else body
                require(a.isNotEmpty())
                if(snap)require(grid!=null&&a[0] in listOf("value","circle","rect","ellipse","image","particles"))
                fun px(token:String):Float=num(token,0f,1f).let{if(snap)grid!!.x(it) else it}
                fun py(token:String):Float=num(token,0f,1f).let{if(snap)grid!!.y(it) else it}
                if(a[0]=="grid"){
                    require(condition==null&&!snap&&grid==null&&a.size==3&&shapes.isEmpty()&&values.isEmpty()&&contour==null&&!matrix)
                    grid=SceneGrid(a[1].toInt(),a[2].toInt())
                }else if(a[0]=="matrix"){
                    require(condition==null&&!snap)
                    require(a.size in listOf(1,3)&&!matrix&&shapes.isEmpty()&&values.isEmpty()&&contour==null)
                    matrixGrid=if(a.size==3)SceneGrid(a[1].toInt(),a[2].toInt())else null
                    matrix=true
                }else if(a[0]=="contour"){
                    require(condition==null&&contour==null&&shapes.isEmpty()&&values.isEmpty())
                    contour=parseContour(a)
                }else if(a[0]=="value"){
                    require(a.size in 7..19&&values.size<MAX_VALUES&&shapes.size+values.size<MAX_DRAWABLES)
                    val source=SceneValueSource.values().firstOrNull{it.name.lowercase(java.util.Locale.ROOT)==a[1]} ?: throw IllegalArgumentException("Unknown source")
                    val x=px(a[2]);val y=py(a[3])
                    val w=num(a[4],.001f,1f);val h=num(a[5],.001f,1f)
                    require(x+w<=1.000001f&&y+h<=1.000001f)
                    val args=a.drop(7)
                    val positional=args.firstOrNull()?.takeIf{!it.contains('=')}
                    val rows=if(positional!=null){require(positional in listOf("1","2","3","4","5","6","7","8"));positional.toInt()}else if(source==SceneValueSource.NOTIFICATIONS)4 else 1
                    require(source==SceneValueSource.NOTIFICATIONS||rows==1)
                    val opts=linkedMapOf<String,String>()
                    for(token in args.drop(if(positional!=null)1 else 0)){
                        val split=token.indexOf('=');require(split>0&&split<token.lastIndex)
                        val key=token.substring(0,split);require(key in setOf("size","align","valign","font","weight","spacing","overflow","format","template")&&!opts.containsKey(key))
                        opts[key]=token.substring(split+1)
                    }
                    val style=SceneTextStyle(opts["size"]?.let{num(it,.005f,.5f)},opts["align"]?:"left",opts["valign"]?:"center",
                        opts["font"]?:"mono",opts["weight"]?:"normal",opts["spacing"]?.let{num(it,.8f,3f)}?:1f,
                        opts["overflow"]?:"ellipsis",opts["format"]?:"raw",opts["template"]?:"{value}")
                    style.validate(source)
                    values.add(SceneValue(source,x,y,w,h,color(a[6]),rows,condition,style))
                }else if(a[0]=="particles"){
                    require(a.size==9||a.size==10)
                    require(countPattern.matches(a[1]))
                    val count=a[1].toInt()
                    require(count in 1..MAX_PARTICLES_PER_COMMAND&&shapes.size+values.size+count<=MAX_DRAWABLES)
                    val x=px(a[2]);val y=py(a[3])
                    val radius=num(a[4],0.001f,1f);val c=color(a[5])
                    val dx=num(a[6],-1f,1f);val dy=num(a[7],-1f,1f);val period=num(a[8],1f,120f)
                    val (motion,formula)=motion(a.getOrNull(9))
                    // Expand once at parse time, with evenly spaced deterministic phases.
                    repeat(count){i->shapes.add(ScenePrimitive(SceneShape.CIRCLE,x,y,radius,radius,c,dx,dy,period,motion,i.toDouble()/count,0.25,motionExpression=formula,condition=condition))}
                }else if(a[0]=="image"){
                    // image slot x y width height opacity [dx dy period [wave]]
                    require(a.size in listOf(7,10,11)&&shapes.size+values.size<MAX_DRAWABLES)
                    require(a[1] in listOf("1","2","3","4"))
                    val slot=a[1].toInt()
                    val x=px(a[2]);val y=py(a[3])
                    val w=num(a[4],0.001f,1f);val h=num(a[5],0.001f,1f)
                    val alpha=(num(a[6],0f,1f)*255+0.5f).toInt()
                    val dx=if(a.size>7)num(a[7],-1f,1f) else 0f
                    val dy=if(a.size>7)num(a[8],-1f,1f) else 0f
                    val period=if(a.size>7)num(a[9],1f,120f) else 1f
                    val (motion,formula)=motion(a.getOrNull(10))
                    shapes.add(ScenePrimitive(SceneShape.IMAGE,x,y,w,h,(alpha shl 24) or 0xffffff,dx,dy,period,motion,imageSlot=slot,motionExpression=formula,condition=condition))
                }else{
                    val circle=a[0]=="circle"
                    require(circle||a[0]=="rect"||a[0]=="ellipse")
                    val base=if(circle)5 else 6
                    require(a.size==base||a.size==base+3||a.size==base+4)
                    require(shapes.size+values.size<MAX_DRAWABLES)
                    val x=px(a[1]);val y=py(a[2])
                    val w=num(a[3],0.001f,1f);val h=if(circle)w else num(a[4],0.001f,1f)
                    val c=color(a[base-1])
                    val dx=if(a.size>base)num(a[base],-1f,1f) else 0f
                    val dy=if(a.size>base)num(a[base+1],-1f,1f) else 0f
                    val period=if(a.size>base)num(a[base+2],1f,120f) else 1f
                    val (motion,formula)=motion(a.getOrNull(base+3))
                    shapes.add(ScenePrimitive(when(a[0]){"circle"->SceneShape.CIRCLE;"ellipse"->SceneShape.ELLIPSE;else->SceneShape.RECT},x,y,w,h,c,dx,dy,period,motion,motionExpression=formula,condition=condition))
                }
            }catch(e:IllegalArgumentException){throw IllegalArgumentException("Invalid command at line "+lineNumber,e)}
        }
        require(shapes.size+values.size+(if(contour!=null)1 else 0)<=MAX_DRAWABLES)
        return WallpaperScene(start,end,shapes.toList(),matrix,values.toList(),matrixGrid,contour)
    }
    private fun parseContour(tokens:List<String>):SceneContour{
        require(tokens.size in 2..8)
        val options=mutableMapOf<String,String>()
        for(token in tokens.drop(2)){
            val key=token.substringBefore('=')
            val value=token.substringAfter('=',"")
            require(value.isNotEmpty()&&options.put(key,value)==null)
        }
        val colors=(options.remove("colors")?:"#FFFFFF").split(',')
        require(colors.size in 1..8)
        val mix=options.remove("mix")
        require(mix==null||colors.size>1)
        val result=SceneContour(
            field=SceneExpression.field(tokens[1]),
            scale=num(options.remove("scale")?:"1",.05f,4f),
            speed=num(options.remove("speed")?:"1",-10f,10f),
            width=num(options.remove("width")?:".004",.0005f,.05f),
            level=num(options.remove("level")?:"0",-999f,999f),
            colors=colors.map(::color),
            mix=if(colors.size>1)SceneExpression.field(mix?:"x") else null
        )
        require(options.isEmpty())
        return result
    }
    // Double quotes group option values; no escape sequences, multiline or executable interpolation.
    private fun tokenize(line:String):List<String>{
        val result=ArrayList<String>();val token=StringBuilder();var quoted=false
        for(c in line){
            if(c=='"'){quoted=!quoted;continue}
            if(!quoted&&(c==' '||c=='\t')){
                if(token.isNotEmpty()){result.add(token.toString());token.clear()}
            }else token.append(c)
        }
        require(!quoted)
        if(token.isNotEmpty())result.add(token.toString())
        require(result.isNotEmpty());return result
    }
    private fun motion(s:String?):Pair<SceneWave,SceneExpression?>{
        if(s==null)return SceneWave.SIN to null
        if(s.startsWith("expr(")&&s.endsWith(")"))return SceneWave.SIN to SceneExpression.parse(s.substring(5,s.length-1),true)
        return wave(s) to null
    }
    private fun wave(s:String):SceneWave=when(s){
        "sin"->SceneWave.SIN;"cos"->SceneWave.COS;"triangle"->SceneWave.TRIANGLE;"saw"->SceneWave.SAW
        else->throw IllegalArgumentException("Unknown waveform")
    }
    private fun color(s:String):Int{
        require(hex.matches(s))
        val v=s.substring(1).toLong(16)
        return (if(s.length==7)v or 0xff000000L else v).toInt()
    }
    private fun num(s:String,min:Float,max:Float):Float{
        val value=if(s.startsWith("calc(")&&s.endsWith(")"))SceneExpression.parse(s.substring(5,s.length-1),false).evaluate(0.0).toFloat()
            else {require(decimal.matches(s));s.toFloat()}
        return value.also{require(it.isFinite()&&it in min..max)}
    }
}
