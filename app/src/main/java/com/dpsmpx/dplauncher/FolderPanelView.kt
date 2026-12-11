// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.*
import com.dpsmpx.dplauncher.core.Entry
import com.dpsmpx.dplauncher.core.FolderPanel

/** One folder, one list. ListView recycles rows and only binds visible app icons. */
internal class FolderPanelView(context:Context,val folderId:String, title:String,
    private val children:List<Entry>,state:FolderPanel,private val label:(Entry)->String,
    private val icon:(Entry,View?)->View,private val unread:(String)->Boolean,
    private val open:(Entry)->Unit,private val openFolder:()->Unit,
    private val edit:()->Unit,private val save:(String?,Int,Int)->Unit):LinearLayout(context){
    private fun dp(value:Int)=(value*resources.displayMetrics.density+.5f).toInt()
    private val header=TextView(context).apply{
        text=title;textSize=14f;maxLines=1;ellipsize=TextUtils.TruncateAt.END
        gravity=Gravity.CENTER_VERTICAL;setPadding(dp(6),0,dp(6),0)
        setTextColor(Color.WHITE)
        if(android.os.Build.VERSION.SDK_INT>=28)isAccessibilityHeading=true
        setOnClickListener{openFolder()}
        setOnLongClickListener{edit();true}
    }
    private val list=ListView(context).apply{
        divider=null;dividerHeight=0;isVerticalScrollBarEnabled=true
        setSelector(android.R.color.transparent)
    }
    private var restoring=true
    private var dirty=false
    private val persistAnchor=Runnable{flushScroll()}
    private var lastHighlight:Boolean?=null
    private var highlightBackground:GradientDrawable?=null
    init{
        orientation=VERTICAL
        setPadding(dp(3),dp(3),dp(3),dp(3))
        addView(header,LayoutParams(-1,dp(30)))
        addView(list,LayoutParams(-1,0,1f))
        refreshHighlight()
        list.adapter=object:BaseAdapter(){
            override fun getCount()=children.size
            override fun getItem(position:Int)=children[position]
            override fun getItemId(position:Int)=position.toLong()
            override fun getView(position:Int,convertView:View?,parent:ViewGroup):View{
                val e=children[position]
                val row=convertView as? LinearLayout ?: LinearLayout(context).apply{
                    orientation=HORIZONTAL;gravity=Gravity.CENTER_VERTICAL
                    layoutParams=AbsListView.LayoutParams(-1,dp(44))
                    addView(FrameLayout(context),LayoutParams(dp(42),-1))
                    addView(TextView(context).apply{
                        setTextColor(Color.WHITE);textSize=13f;maxLines=1;ellipsize=TextUtils.TruncateAt.END
                    },LayoutParams(0,-2,1f))
                }
                val box=row.getChildAt(0) as FrameLayout
                val old=box.getChildAt(0)
                val picture=icon(e,old)
                picture.isClickable=false;picture.isLongClickable=false;picture.isFocusable=false
                if(old!==picture){box.removeAllViews();box.addView(picture,FrameLayout.LayoutParams(-1,-1))}
                (row.getChildAt(1) as TextView).text=label(e)
                row.contentDescription=picture.contentDescription
                return row
            }
        }
        list.setOnItemClickListener{_,_,index,_->children.getOrNull(index)?.let(open)}
        list.setOnItemLongClickListener{_,_,_,_->edit();true}
        list.setOnTouchListener{v,event->
            when(event.actionMasked){
                MotionEvent.ACTION_DOWN,MotionEvent.ACTION_MOVE->v.parent?.requestDisallowInterceptTouchEvent(true)
                MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL->v.parent?.requestDisallowInterceptTouchEvent(false)
            }
            false
        }
        val (index,offset)=state.resolve(children)
        list.setSelectionFromTop(index,-dp(offset))
        list.post{restoring=false}
        list.setOnScrollListener(object:AbsListView.OnScrollListener{
            override fun onScrollStateChanged(view:AbsListView?,scrollState:Int){
                if(scrollState==AbsListView.OnScrollListener.SCROLL_STATE_IDLE&&!restoring)flushScroll()
            }
            override fun onScroll(view:AbsListView?,firstVisibleItem:Int,visibleItemCount:Int,totalItemCount:Int){
                if(restoring||visibleItemCount==0)return
                dirty=true
                removeCallbacks(persistAnchor)
                postDelayed(persistAnchor,350)
            }
        })
    }
    fun refreshHighlight(){
        val fresh=unread(folderId)
        if(lastHighlight==fresh&&background===highlightBackground&&highlightBackground!=null)return
        val next=GradientDrawable().apply{
            setColor(0xe6263542.toInt());cornerRadius=dp(8).toFloat()
            setStroke(dp(if(fresh)2 else 1),if(fresh)0xff35c8e8.toInt() else 0xff627381.toInt())
        }
        background=next;highlightBackground=next;lastHighlight=fresh
        header.setTextColor(if(fresh)0xff8ceaff.toInt() else Color.WHITE)
        header.contentDescription=if(fresh)context.getString(R.string.unopened_accessibility,header.text) else header.text
    }
    fun flushScroll(){
        removeCallbacks(persistAnchor)
        if(!dirty||restoring||list.childCount==0)return
        dirty=false
        val index=list.firstVisiblePosition.coerceAtLeast(0)
        val offset=(-list.getChildAt(0).top/resources.displayMetrics.density).toInt().coerceIn(0,2048)
        save(children.getOrNull(index)?.id,index,offset)
    }
    override fun onDetachedFromWindow(){removeCallbacks(persistAnchor);super.onDetachedFromWindow()}
}
