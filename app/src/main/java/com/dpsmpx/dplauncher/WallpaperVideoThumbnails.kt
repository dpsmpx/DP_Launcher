// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.io.File
import java.util.concurrent.Executors

/** Decode currently bound rows off the UI thread, with bounded cache and stale-row guards. */
internal class WallpaperVideoThumbnails(
    private val context:Context,private val ids:List<String>,private val labels:List<String>,
    private val thumbnail:(String)->Bitmap?={id->decode(VideoWallpaperStore.file(context,id))}
):BaseAdapter(){
    private val worker=Executors.newSingleThreadExecutor()
    private val main=Handler(Looper.getMainLooper())
    private val cache=object:LruCache<String,Bitmap>(4*1024*1024){
        override fun sizeOf(key:String,value:Bitmap)=value.allocationByteCount
    }
    private var closed=false
    private val failed=hashSetOf<String>()
    private val pending=linkedMapOf<String,MutableList<ImageView>>()
    private var running:String?=null
    // Keep at most one submitted worker task; discard queued rows when recycled.
    private fun drain(){
        if(closed||running!=null)return
        val id=pending.entries.lastOrNull{it.value.isNotEmpty()}?.key ?: return
        running=id
        worker.execute{
            val bitmap=runCatching{thumbnail(id)}.getOrNull()
            main.post{
                val targets=pending.remove(id).orEmpty()
                running=null
                if(closed){bitmap?.recycle();return@post}
                if(bitmap!=null){
                    if(targets.isEmpty())bitmap.recycle()
                    else{
                        cache.put(id,bitmap)
                        targets.filter{it.tag==id}.forEach{it.setImageBitmap(bitmap)}
                    }
                }else if(targets.isNotEmpty())failed.add(id)
                drain()
            }
        }
    }
    private fun dp(value:Int)=(value*context.resources.displayMetrics.density+.5f).toInt()
    override fun getCount()=ids.size
    override fun getItem(position:Int)=ids[position]
    override fun getItemId(position:Int)=position.toLong()
    override fun getView(position:Int,convertView:View?,parent:ViewGroup):View{
        val row=convertView as? LinearLayout ?: LinearLayout(context).apply{
            orientation=LinearLayout.HORIZONTAL;gravity=android.view.Gravity.CENTER_VERTICAL
            setPadding(dp(16),dp(6),dp(16),dp(6))
            addView(ImageView(context).apply{
                scaleType=ImageView.ScaleType.CENTER_CROP
                importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
            },LinearLayout.LayoutParams(dp(80),dp(64)))
            addView(TextView(context).apply{setPadding(dp(12),0,0,0);textSize=16f},
                LinearLayout.LayoutParams(0,-2,1f))
        }
        val image=row.getChildAt(0) as ImageView
        (row.getChildAt(1) as TextView).text=labels[position]
        // A recycled row must never show a previous video's thumbnail.
        pending.values.forEach{it.remove(image)}
        val iterator=pending.entries.iterator()
        while(iterator.hasNext()){
            val entry=iterator.next()
            if(entry.key!=running&&entry.value.isEmpty())iterator.remove()
        }
        val id=ids[position]
        image.tag=id
        image.setImageBitmap(cache.get(id))
        if(!closed&&id !in failed&&cache.get(id)==null){
            pending.getOrPut(id){mutableListOf()}.add(image)
            drain()
        }
        return row
    }
    fun close(){
        closed=true;pending.clear();failed.clear();worker.shutdownNow();cache.evictAll()
    }
    companion object{
        internal fun decode(file:File):Bitmap?{
            if(!file.isFile||Thread.currentThread().isInterrupted)return null
            val retriever=MediaMetadataRetriever()
            return try{
                retriever.setDataSource(file.absolutePath)
                val frame=if(Build.VERSION.SDK_INT>=27)
                    retriever.getScaledFrameAtTime(0,MediaMetadataRetriever.OPTION_CLOSEST_SYNC,160,120)
                else retriever.getFrameAtTime(0,MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                frame?.let{
                    if(it.width<=160&&it.height<=120)it else{
                        val scale=minOf(160f/it.width,120f/it.height)
                        Bitmap.createScaledBitmap(it,(it.width*scale).toInt().coerceAtLeast(1),(it.height*scale).toInt().coerceAtLeast(1),true).also{small->if(small!==it)it.recycle()}
                    }
                }
            }catch(_:RuntimeException){null}finally{runCatching{retriever.release()}}
        }
    }
}
