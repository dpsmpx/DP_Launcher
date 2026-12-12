// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextUtils
import android.view.View
import com.dpsmpx.dplauncher.core.BottomFeedback
import com.dpsmpx.dplauncher.core.BottomPhase
import kotlin.math.abs
import com.dpsmpx.dplauncher.core.CarouselLayout

/** Non-interactive translucent models, never task screenshots or captured window content. */
internal class NavigationCarouselView(context:Context):View(context){
    private val density=resources.displayMetrics.density
    private var compactScale=1f
    private val paint=android.text.TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val rect=RectF()
    private var cards=emptyList<NavigationRecents.Card>()
    private var state=BottomFeedback(BottomPhase.CAROUSEL)
    private var loading=true
    var presentedPackage:String?=null
        private set
    init{
        importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        isClickable=false;isFocusable=false
    }
    fun update(items:List<NavigationRecents.Card>,feedback:BottomFeedback,pending:Boolean){
        if(cards===items&&state==feedback&&loading==pending)return
        // A replaced model list must never authorize a selection drawn from an old list.
        if(cards!==items||pending||feedback.phase==BottomPhase.CANCEL||
            feedback.offset !in items.indices||!feedback.position.isFinite()||
            (feedback.phase==BottomPhase.OPEN&&presentedPackage!=items.getOrNull(feedback.offset)?.packageName))
            presentedPackage=null
        cards=items;state=feedback;loading=pending
        invalidate()
    }
    override fun onSizeChanged(w:Int,h:Int,oldw:Int,oldh:Int){
        super.onSizeChanged(w,h,oldw,oldh)
        presentedPackage=null
    }
    override fun onDetachedFromWindow(){
        presentedPackage=null
        super.onDetachedFromWindow()
    }
    override fun onWindowVisibilityChanged(visibility:Int){
        super.onWindowVisibilityChanged(visibility)
        if(visibility!=VISIBLE)presentedPackage=null
    }
    private fun dp(value:Float)=value*density*compactScale
    private fun rounded(c:Canvas,l:Float,t:Float,r:Float,b:Float,radius:Float,color:Int){
        paint.style=Paint.Style.FILL;paint.color=color
        rect.set(l,t,r,b);c.drawRoundRect(rect,dp(radius),dp(radius),paint)
    }
    private fun text(c:Canvas,value:String,x:Float,y:Float,maxWidth:Float,size:Float,color:Int,bold:Boolean=false){
        paint.style=Paint.Style.FILL;paint.color=color;paint.textSize=dp(size)
        paint.typeface=if(bold)Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        paint.textAlign=Paint.Align.CENTER
        val shown=TextUtils.ellipsize(value,paint,maxWidth.coerceAtLeast(1f),TextUtils.TruncateAt.END)
        c.drawText(shown.toString(),x,y,paint)
    }
    override fun onDraw(canvas:Canvas){
        super.onDraw(canvas)
        if(width<=0||height<=0){presentedPackage=null;return}
        val w=width.toFloat();val h=height.toFloat()
        val cx=w/2f
        val layout=CarouselLayout.fit(w/density,h/density) ?: run{presentedPackage=null;return}
        compactScale=layout.scale
        val top=layout.top*density
        val modelH=layout.modelHeight*density
        val modelW=layout.modelWidth*density
        val gap=layout.gap*density
        val selected=state.offset
        if(cards.isNotEmpty()&&!loading&&(selected !in cards.indices||!state.position.isFinite())){
            presentedPackage=null;return
        }
        val position=state.position.coerceIn(0f,(cards.size-1).coerceAtLeast(0).toFloat())
        // A light translucent backdrop, leaving the foreground app recognizable.
        rounded(canvas,dp(4f),0f,w-dp(4f),h,20f,Color.argb(78,12,17,25))
        if(cards.isEmpty()||loading){
            text(canvas,AppLanguage.text(context,if(loading)R.string.nav_carousel_loading else R.string.nav_feedback_empty),
                cx,h/2f,w-dp(24f),15f,Color.WHITE,true)
            presentedPackage=null
        }else{
            // Far windows first, selected window last. Continuous fractional translation
            // follows the finger without queuing an animation for every MotionEvent.
            for(i in CarouselLayout.drawOrder(position,selected,cards.size))
                drawCard(canvas,cards[i],i-position,cx,top,modelW,modelH,gap,i==selected)
            text(canvas,AppLanguage.text(context,R.string.nav_feedback_card,cards[selected].label,selected+1,cards.size),
                cx,h-dp(44f),w-dp(24f),16f,Color.WHITE,true)
            if(state.phase==BottomPhase.CAROUSEL)presentedPackage=cards[selected].packageName
            else if(state.phase!=BottomPhase.OPEN||presentedPackage!=cards[selected].packageName)presentedPackage=null
        }
        val hint=AppLanguage.text(context,when(state.phase){
            BottomPhase.OPEN->R.string.nav_feedback_open
            BottomPhase.CANCEL->R.string.nav_feedback_cancel
            else->when(state.releasePhase){
                BottomPhase.HOME->R.string.nav_feedback_choose_home
                BottomPhase.RECENTS->R.string.nav_feedback_choose_recents
                else->R.string.nav_feedback_choose
            }
        })
        val accent=when(state.phase){
            BottomPhase.OPEN->Color.rgb(125,244,184)
            BottomPhase.CANCEL->Color.rgb(255,195,126)
            else->Color.rgb(210,226,245)
        }
        text(canvas,hint,cx,h-dp(18f),w-dp(20f),12f,accent,true)
    }
    private fun drawCard(c:Canvas,card:NavigationRecents.Card,relative:Float,cx:Float,top:Float,
        modelW:Float,modelH:Float,gap:Float,selected:Boolean){
        val distance=abs(relative)
        val scale=(1f-distance*0.12f).coerceIn(0.68f,1f)
        val ww=modelW*scale;val hh=modelH*scale
        val center=cx-relative*gap*state.direction
        val left=center-ww/2f;val right=center+ww/2f
        val y=top+(modelH-hh)/2f;val bottom=y+hh
        if(right<0f||left>width)return
        val surface=if(selected)Color.argb(205,29,43,59) else Color.argb(145,39,49,65)
        rounded(c,left,y,right,bottom,14f,surface)
        rounded(c,left+dp(3f),y+dp(3f),right-dp(3f),y+dp(31f),10f,
            if(selected)Color.argb(190,55,78,99) else Color.argb(115,66,79,95))
        val stroke=when{
            selected&&state.phase==BottomPhase.OPEN->Color.rgb(111,245,170)
            selected&&state.phase==BottomPhase.CANCEL->Color.rgb(255,177,106)
            selected->Color.rgb(149,209,255)
            else->Color.argb(155,150,164,183)
        }
        paint.style=Paint.Style.STROKE;paint.strokeWidth=dp(if(selected)2.5f else 1f);paint.color=stroke
        rect.set(left+dp(1f),y+dp(1f),right-dp(1f),bottom-dp(1f))
        c.drawRoundRect(rect,dp(14f),dp(14f),paint)
        // Model title and icon represent the app, not fabricated content.
        text(c,card.label,center,y+dp(21f),ww-dp(16f),11f,Color.WHITE,selected)
        val iconSize=minOf(dp(56f)*scale,hh*0.26f,ww*0.44f).toInt().coerceAtLeast(1)
        val ix=(center-iconSize/2f).toInt()
        val iy=(y+hh*0.44f-iconSize/2f).toInt()
        card.icon.setBounds(ix,iy,ix+iconSize,iy+iconSize)
        card.icon.draw(c)
        text(c,card.label,center,(iy+iconSize+dp(21f)).coerceAtMost(bottom-dp(9f)),
            ww-dp(14f),12f,Color.WHITE,selected)
        rounded(c,center-ww*0.17f,bottom-dp(10f),center+ww*0.17f,bottom-dp(7f),2f,
            Color.argb(if(selected)195 else 90,223,236,250))
    }
}
