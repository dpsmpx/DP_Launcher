// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.graphics.*
import android.graphics.drawable.Drawable
import com.dpsmpx.dplauncher.core.Entry
import com.dpsmpx.dplauncher.core.FolderSymbols
import kotlin.math.min

/** A folder silhouette always surrounds a single category, custom or child-app emblem. */
internal class FolderIconDrawable private constructor(
    private val color:Int,
    private val emblem:Drawable?,
    private val resource:Int,
    private val cache:FolderArtworkCache?
):Drawable(){
    // ImageView keeps 48x48 drawable bounds and applies FIT_CENTER via its matrix.
    var targetPixels=0
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    private val path=Path().apply{
        moveTo(3f,13f);lineTo(3f,9f);quadTo(3f,5f,7f,5f)
        lineTo(18f,5f);lineTo(24f,11f);lineTo(41f,11f);quadTo(45f,11f,45f,15f)
        lineTo(45f,38f);quadTo(45f,42f,41f,42f);lineTo(7f,42f);quadTo(3f,42f,3f,38f);close()
    }
    private var opacity=255
    override fun draw(canvas:Canvas){
        val b=bounds
        if(b.isEmpty)return
        // FIT_CENTER uses origin-based bounds. Rasterizing a translated path at
        // the origin can change subpixel coverage at fractional scales.
        if(cache!=null && opacity==255 && paint.colorFilter==null &&
            b.left==0 && b.top==0 && b.width()==b.height()){
            val image=cache.image(resource,color,targetPixels,this)
            if(image!=null){
                canvas.drawBitmap(image,null,b,bitmapPaint)
                return
            }
        }
        cache?.direct()
        drawArtwork(canvas,b.width(),b.height(),b.left,b.top)
    }
    internal fun drawArtwork(canvas:Canvas,width:Int,height:Int,left:Int,top:Int){
        val scale=min(width,height)/48f
        val save=canvas.save()
        canvas.translate(left+width/2f-24*scale,top+height/2f-24*scale)
        canvas.scale(scale,scale)
        paint.color=color;paint.alpha=opacity
        canvas.drawPath(path,paint)
        paint.color=Color.BLACK;paint.alpha=opacity*36/255
        canvas.drawRoundRect(3f,15f,45f,42f,5f,5f,paint)
        emblem?.let{it.setBounds(12,16,36,40);it.alpha=opacity;it.draw(canvas)}
        canvas.restoreToCount(save)
    }
    override fun getIntrinsicWidth()=48
    override fun getIntrinsicHeight()=48
    override fun setAlpha(alpha:Int){opacity=alpha.coerceIn(0,255);invalidateSelf()}
    override fun setColorFilter(colorFilter:ColorFilter?){paint.colorFilter=colorFilter;emblem?.colorFilter=colorFilter;invalidateSelf()}
    @Suppress("DEPRECATION")
    override fun getOpacity()=PixelFormat.TRANSLUCENT
    companion object {
        private val bitmapPaint=Paint(Paint.FILTER_BITMAP_FLAG)
        private data class Art(val color:Int,val drawable:Int,val label:Int)
        private val arts=mapOf(
            "generic" to Art(0xff607d8b.toInt(),R.drawable.folder_symbol_generic,R.string.folder_symbol_generic),
            "unknown" to Art(0xff607d8b.toInt(),R.drawable.folder_symbol_unknown,R.string.folder_symbol_unknown),
            "new" to Art(0xff087e9a.toInt(),R.drawable.folder_symbol_new,R.string.folder_symbol_new),
            "archive" to Art(0xff666d78.toInt(),R.drawable.folder_symbol_archive,R.string.folder_symbol_archive),
            "games" to Art(0xff7052c4.toInt(),R.drawable.folder_symbol_games,R.string.folder_symbol_games),
            "media" to Art(0xff2279c5.toInt(),R.drawable.folder_symbol_media,R.string.folder_symbol_media),
            "social" to Art(0xff087f76.toInt(),R.drawable.folder_symbol_social,R.string.folder_symbol_social),
            "maps" to Art(0xff167ead.toInt(),R.drawable.folder_symbol_maps,R.string.folder_symbol_maps),
            "news" to Art(0xffc44950.toInt(),R.drawable.folder_symbol_news,R.string.folder_symbol_news),
            "productivity" to Art(0xffbc711e.toInt(),R.drawable.folder_symbol_productivity,R.string.folder_symbol_productivity),
            "art_design" to Art(0xffa84c9b.toInt(),R.drawable.folder_symbol_art_design,R.string.folder_symbol_art_design),
            "auto_vehicles" to Art(0xff4f6881.toInt(),R.drawable.folder_symbol_auto_vehicles,R.string.folder_symbol_auto_vehicles),
            "beauty" to Art(0xffc05b87.toInt(),R.drawable.folder_symbol_beauty,R.string.folder_symbol_beauty),
            "books_reference" to Art(0xff966d44.toInt(),R.drawable.folder_symbol_books_reference,R.string.folder_symbol_books_reference),
            "business" to Art(0xff4d697d.toInt(),R.drawable.folder_symbol_business,R.string.folder_symbol_business),
            "comics" to Art(0xffb57825.toInt(),R.drawable.folder_symbol_comics,R.string.folder_symbol_comics),
            "communication" to Art(0xff087f76.toInt(),R.drawable.folder_symbol_communication,R.string.folder_symbol_communication),
            "dating" to Art(0xffc34e77.toInt(),R.drawable.folder_symbol_dating,R.string.folder_symbol_dating),
            "development" to Art(0xff38568f.toInt(),R.drawable.folder_symbol_development,R.string.folder_symbol_development),
            "education" to Art(0xff5368aa.toInt(),R.drawable.folder_symbol_education,R.string.folder_symbol_education),
            "entertainment" to Art(0xff9658b8.toInt(),R.drawable.folder_symbol_entertainment,R.string.folder_symbol_entertainment),
            "events" to Art(0xffb15c42.toInt(),R.drawable.folder_symbol_events,R.string.folder_symbol_events),
            "finance" to Art(0xff397c55.toInt(),R.drawable.folder_symbol_finance,R.string.folder_symbol_finance),
            "food_drink" to Art(0xffb9632d.toInt(),R.drawable.folder_symbol_food_drink,R.string.folder_symbol_food_drink),
            "health_fitness" to Art(0xff2b8c69.toInt(),R.drawable.folder_symbol_health_fitness,R.string.folder_symbol_health_fitness),
            "house_home" to Art(0xff9d7140.toInt(),R.drawable.folder_symbol_house_home,R.string.folder_symbol_house_home),
            "libraries_demo" to Art(0xff546e7a.toInt(),R.drawable.folder_symbol_libraries_demo,R.string.folder_symbol_libraries_demo),
            "lifestyle" to Art(0xff4b9074.toInt(),R.drawable.folder_symbol_lifestyle,R.string.folder_symbol_lifestyle),
            "maps_navigation" to Art(0xff167ead.toInt(),R.drawable.folder_symbol_maps_navigation,R.string.folder_symbol_maps_navigation),
            "medical" to Art(0xffbd4e50.toInt(),R.drawable.folder_symbol_medical,R.string.folder_symbol_medical),
            "music_audio" to Art(0xff6a55ac.toInt(),R.drawable.folder_symbol_music_audio,R.string.folder_symbol_music_audio),
            "news_magazines" to Art(0xffc44950.toInt(),R.drawable.folder_symbol_news_magazines,R.string.folder_symbol_news_magazines),
            "parenting" to Art(0xffa46c9b.toInt(),R.drawable.folder_symbol_parenting,R.string.folder_symbol_parenting),
            "personalization" to Art(0xff805bb0.toInt(),R.drawable.folder_symbol_personalization,R.string.folder_symbol_personalization),
            "photography" to Art(0xff2d7599.toInt(),R.drawable.folder_symbol_photography,R.string.folder_symbol_photography),
            "shopping" to Art(0xffb6762d.toInt(),R.drawable.folder_symbol_shopping,R.string.folder_symbol_shopping),
            "sports" to Art(0xff35885c.toInt(),R.drawable.folder_symbol_sports,R.string.folder_symbol_sports),
            "tools" to Art(0xff527080.toInt(),R.drawable.folder_symbol_tools,R.string.folder_symbol_tools),
            "travel_local" to Art(0xff367fa1.toInt(),R.drawable.folder_symbol_travel_local,R.string.folder_symbol_travel_local),
            "video_players" to Art(0xff2878ba.toInt(),R.drawable.folder_symbol_video_players,R.string.folder_symbol_video_players),
            "weather" to Art(0xff4d88b0.toInt(),R.drawable.folder_symbol_weather,R.string.folder_symbol_weather)
        )
        fun label(context:Context,key:String)=context.getString(arts.getValue(FolderSymbols.normalize(key)).label)
        fun make(context:Context,e:Entry,child:Drawable?,cache:FolderArtworkCache?=null):FolderIconDrawable{
            val art=arts.getValue(FolderSymbols.forFolder(e.id,e.folderSymbol))
            val color=if(e.folderColor==0xff80cbc4.toInt())art.color else e.folderColor
            val emblem=child?.constantState?.newDrawable(context.resources)?.mutate() ?: child ?: context.getDrawable(art.drawable)?.mutate()
            val resource=if(child==null && e.folderIcon==null && emblem!=null)art.drawable else 0
            return FolderIconDrawable(color,emblem,resource,cache)
        }
    }
}
