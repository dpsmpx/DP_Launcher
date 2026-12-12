// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dpsmpx.dplauncher.core.BottomFeedback
import com.dpsmpx.dplauncher.core.BottomPhase
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NavigationCarouselViewTest{
    @Test fun fractionalMotionChangesRenderedWindowsAndOnlyDrawnSelectionIsPresented(){
        val inst=InstrumentationRegistry.getInstrumentation()
        inst.runOnMainSync{
            val ctx=inst.targetContext
            val view=NavigationCarouselView(ctx)
            val density=ctx.resources.displayMetrics.density
            val w=(360*density).toInt();val h=(340*density).toInt()
            view.layout(0,0,w,h)
            val items=listOf(Color.RED,Color.GREEN,Color.BLUE).mapIndexed{i,color->
                NavigationRecents.Card("dp.test.$i","App $i",ColorDrawable(color),Intent())
            }
            fun frame():Bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888).also{view.draw(Canvas(it))}
            view.update(emptyList(),BottomFeedback(BottomPhase.CAROUSEL),true)
            frame().let{bmp->
                try{assertTrue(Color.alpha(bmp.getPixel(w/2,h/4)) in 1..254);assertNull(view.presentedPackage)}
                finally{bmp.recycle()}
            }
            view.update(items,BottomFeedback(BottomPhase.CAROUSEL,0,0f),false)
            val first=frame()
            try{
                assertEquals("dp.test.0",view.presentedPackage)
                view.update(items,BottomFeedback(BottomPhase.CAROUSEL,0,0.35f),false)
                val between=frame()
                try{assertFalse("Fractional movement must change pixels before next index",first.sameAs(between))}
                finally{between.recycle()}
                assertEquals("dp.test.0",view.presentedPackage)
                view.update(items,BottomFeedback(BottomPhase.CAROUSEL,1,1f),false)
                assertEquals("dp.test.0",view.presentedPackage)
                frame().recycle()
                assertEquals("dp.test.1",view.presentedPackage)
                view.update(items,BottomFeedback(BottomPhase.OPEN,2,2f),false)
                frame().recycle()
                assertNull("Opening must not authorize an unpresented app",view.presentedPackage)
                view.update(emptyList(),BottomFeedback(BottomPhase.CAROUSEL),false)
                frame().recycle();assertNull(view.presentedPackage)
            }finally{first.recycle()}
        }
    }
    @Test fun pendingCancelResizeAndInvalidSelectionRevokePresentation(){
        val inst=InstrumentationRegistry.getInstrumentation()
        inst.runOnMainSync{
            val ctx=inst.targetContext
            val view=NavigationCarouselView(ctx)
            val d=ctx.resources.displayMetrics.density
            val w=(360*d).toInt();val h=(340*d).toInt()
            view.layout(0,0,w,h)
            val items=listOf(NavigationRecents.Card("dp.test","App",ColorDrawable(Color.BLUE),Intent()))
            val choose=BottomFeedback(BottomPhase.CAROUSEL,0,0f)
            fun draw(){
                val bmp=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
                try{view.draw(Canvas(bmp))}finally{bmp.recycle()}
            }
            fun show(){view.update(items,choose,false);draw();assertEquals("dp.test",view.presentedPackage)}
            show()
            view.update(items,BottomFeedback(BottomPhase.OPEN,0,0f),false);draw()
            assertEquals("dp.test",view.presentedPackage)
            view.update(items,BottomFeedback(BottomPhase.CANCEL),false)
            assertNull(view.presentedPackage);draw();assertNull(view.presentedPackage)
            show()
            view.update(items,choose,true)
            assertNull(view.presentedPackage);draw();assertNull(view.presentedPackage)
            show()
            view.layout(0,0,w-1,h);assertNull(view.presentedPackage)
            draw();assertEquals("dp.test",view.presentedPackage)
            for(bad in listOf(BottomFeedback(BottomPhase.CAROUSEL,-1),
                BottomFeedback(BottomPhase.CAROUSEL,1),BottomFeedback(BottomPhase.CAROUSEL,0,Float.NaN))){
                view.update(items,bad,false)
                assertNull(view.presentedPackage);draw();assertNull(view.presentedPackage)
                show()
            }
        }
    }
    @Test fun compactLandscapeAndReplacementDoNotAuthorizeOldCard(){
        val inst=InstrumentationRegistry.getInstrumentation()
        inst.runOnMainSync{
            val ctx=inst.targetContext
            val view=NavigationCarouselView(ctx)
            val d=ctx.resources.displayMetrics.density
            val w=(640*d).toInt();val h=(120*d).toInt()
            view.layout(0,0,w,h)
            fun card(id:String)=NavigationRecents.Card(id,id,ColorDrawable(Color.BLUE),Intent())
            fun draw(){val bmp=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);try{view.draw(Canvas(bmp))}finally{bmp.recycle()}}
            view.update(listOf(card("old")),BottomFeedback(BottomPhase.CAROUSEL),false);draw()
            assertEquals("old",view.presentedPackage)
            view.update(listOf(card("new")),BottomFeedback(BottomPhase.OPEN),false)
            assertNull(view.presentedPackage);draw();assertNull(view.presentedPackage)
            view.update(listOf(card("new")),BottomFeedback(BottomPhase.CAROUSEL),false);draw()
            assertEquals("new",view.presentedPackage)
        }
    }
}
