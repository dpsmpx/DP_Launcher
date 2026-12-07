// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.graphics.Color
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20
import android.view.Surface
import com.dpsmpx.dplauncher.core.WallpaperConfig
import com.dpsmpx.dplauncher.core.WallpaperPalette
import com.dpsmpx.dplauncher.core.WallpaperScene

/**
 * One-shot GPU producer for a static wallpaper frame. No Canvas connection,
 * no decoder, no retained EGL objects, no ownership of the borrowed Surface.
 * Call only after releasing the video producer on the same thread.
 */
internal object VideoFallback{
    fun color(config:WallpaperConfig,scene:WallpaperScene?):Int=config.solidColor ?: scene?.startColor ?: when(config.palette){
        WallpaperPalette.OCEAN->0xff06182e.toInt()
        WallpaperPalette.FOREST->0xff071b18.toInt()
        WallpaperPalette.DUSK->0xff24162d.toInt()
        WallpaperPalette.MONO->0xff11151b.toInt()
    }
    fun draw(surface:Surface,color:Int):Boolean{
        if(!surface.isValid||EGL14.eglGetCurrentContext()!=EGL14.EGL_NO_CONTEXT)return false
        val display=EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if(display==EGL14.EGL_NO_DISPLAY)return false
        var initialized=false
        var context=EGL14.EGL_NO_CONTEXT
        var window=EGL14.EGL_NO_SURFACE
        var current=false
        try{
            initialized=EGL14.eglInitialize(display,IntArray(1),0,IntArray(1),0)
            if(!initialized)return false
            val configs=arrayOfNulls<EGLConfig>(1);val count=IntArray(1)
            val attributes=intArrayOf(EGL14.EGL_SURFACE_TYPE,EGL14.EGL_WINDOW_BIT,
                EGL14.EGL_RENDERABLE_TYPE,EGL14.EGL_OPENGL_ES2_BIT,EGL14.EGL_RED_SIZE,8,
                EGL14.EGL_GREEN_SIZE,8,EGL14.EGL_BLUE_SIZE,8,EGL14.EGL_ALPHA_SIZE,0,EGL14.EGL_NONE)
            if(!EGL14.eglChooseConfig(display,attributes,0,configs,0,1,count,0)||count[0]==0)return false
            val config=configs[0] ?: return false
            context=EGL14.eglCreateContext(display,config,EGL14.EGL_NO_CONTEXT,
                intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION,2,EGL14.EGL_NONE),0)
            if(context==EGL14.EGL_NO_CONTEXT)return false
            window=EGL14.eglCreateWindowSurface(display,config,surface,intArrayOf(EGL14.EGL_NONE),0)
            if(window==EGL14.EGL_NO_SURFACE)return false
            current=EGL14.eglMakeCurrent(display,window,window,context)
            if(!current)return false
            GLES20.glClearColor(Color.red(color)/255f,Color.green(color)/255f,Color.blue(color)/255f,1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            return GLES20.glGetError()==GLES20.GL_NO_ERROR&&EGL14.eglSwapBuffers(display,window)
        }catch(e:Exception){return false}
        finally{
            if(current)EGL14.eglMakeCurrent(display,EGL14.EGL_NO_SURFACE,EGL14.EGL_NO_SURFACE,EGL14.EGL_NO_CONTEXT)
            if(window!=EGL14.EGL_NO_SURFACE)EGL14.eglDestroySurface(display,window)
            if(context!=EGL14.EGL_NO_CONTEXT)EGL14.eglDestroyContext(display,context)
            if(initialized)EGL14.eglTerminate(display)
        }
    }
}
