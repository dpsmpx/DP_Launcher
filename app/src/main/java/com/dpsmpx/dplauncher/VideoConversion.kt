// SPDX-License-Identifier: GPL-3.0-only
@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
package com.dpsmpx.dplauncher

import android.app.Activity
import android.app.AlertDialog
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.*
import androidx.media3.transformer.*
import com.dpsmpx.dplauncher.core.*
import java.io.File
import java.util.UUID
import java.util.concurrent.Executors

/** Main-thread controller, bounded private staging and cancellable Media3 export. */
internal class VideoConversion(
    private val activity:Activity,
    private val options:VideoConversionOptions,
    private val size:Pair<Int,Int>,
    private val finished:(String?)->Unit
){
    private val main=Handler(Looper.getMainLooper())
    private val worker=Executors.newSingleThreadExecutor()
    private val directory=File(activity.cacheDir,"video-conversion-"+UUID.randomUUID().toString())
    private val source=File(directory,"source")
    private val output=File(directory,"converted.mp4")
    private var dialog:AlertDialog?=null
    private var transformer:Transformer?=null
    private var preview:VideoView?=null
    @Volatile private var closed=false
    private var duration=0L
    private var exportStarted=0L
    private var currentClip:VideoClip?=null
    private var currentSoftware=false
    private var lastProgress=-1
    private var lastAdvance=0L
    private var lastOutputBytes=0L
    private var exportGeneration=0
    private var compatibilityPrompt:AlertDialog?=null
    private var progressView:ProgressBar?=null
    private var progressLabel:TextView?=null
    private val poll=object:Runnable{
        override fun run(){
            val current=transformer ?: return
            if(closed)return
            val now=android.os.SystemClock.elapsedRealtime()
            if(output.length()>VideoPolicy.MAX_BYTES){exportGeneration++;transformer=null;runCatching{current.cancel()};retryExport();return}
            if(now-exportStarted>3_600_000L||now-lastAdvance>90_000L){
                exportGeneration++;transformer=null;runCatching{current.cancel()};retryExport();return
            }
            val progress=ProgressHolder()
            val state=current.getProgress(progress)
            val determinate=state==Transformer.PROGRESS_STATE_AVAILABLE
            progressView?.isIndeterminate=!determinate
            val bytes=output.length()
            if((determinate&&progress.progress>lastProgress)||bytes>lastOutputBytes){
                lastProgress=if(determinate)progress.progress else lastProgress
                lastOutputBytes=bytes;lastAdvance=now
            }
            if(determinate){
                progressView?.progress=progress.progress
                progressLabel?.text="${progress.progress}%"
            }
            main.postDelayed(this,500)
        }
    }
    private fun dp(value:Int)=(value*activity.resources.displayMetrics.density).toInt()
    private fun layout()=LinearLayout(activity).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(18),dp(10),dp(18),dp(10))}
    private fun label(text:String)=TextView(activity).apply{this.text=text}
    fun start(uri:Uri){
        val waiting=AlertDialog.Builder(activity).setTitle(R.string.video_conversion_reading)
            .setView(ProgressBar(activity)).setNegativeButton(android.R.string.cancel){_,_->close()}.create()
        waiting.setOnCancelListener{close()};dialog=waiting;waiting.show()
        worker.execute{
            val result=runCatching{
                check(directory.mkdirs())
                (activity.contentResolver.openInputStream(uri) ?: error("No source")).use{input->
                    source.outputStream().use{VideoPolicy.copy(input,it,VideoPolicy.MAX_SOURCE_BYTES)}
                }
                val retriever=MediaMetadataRetriever()
                try{
                    retriever.setDataSource(source.absolutePath)
                    require(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)=="yes")
                    val ms=retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: error("No duration")
                    require(ms in 1..VideoPolicy.MAX_SOURCE_DURATION_MS)
                    ms
                }finally{retriever.release()}
            }
            main.post{
                if(closed){directory.deleteRecursively();return@post}
                waiting.dismiss();dialog=null
                result.onFailure{android.util.Log.w("DPLauncher","Video source rejected",it);fail(R.string.video_source_failed)}.onSuccess{duration=it;trimDialog()}
            }
        }
    }
    private fun trimDialog(){
        val content=layout()
        val video=VideoView(activity);preview=video
        content.addView(video,LinearLayout.LayoutParams(-1,dp(200)))
        val status=label("");content.addView(status)
        fun field(title:Int,initial:Long):EditText{
            content.addView(label(activity.getString(title)))
            return EditText(activity).apply{
                inputType=android.text.InputType.TYPE_CLASS_NUMBER
                setText(initial.toString());content.addView(this)
            }
        }
        val start=field(R.string.video_conversion_start,0)
        val end=field(R.string.video_conversion_end,duration)
        fun clip():VideoClip?=runCatching{
            VideoClip(start.text.toString().toLong(),end.text.toString().toLong()).also{it.validate(duration)}
        }.getOrNull()
        fun update(){
            val c=clip()
            status.text=if(c==null)activity.getString(R.string.video_conversion_range_error,duration)
                else activity.getString(R.string.video_conversion_summary,size.first,size.second,options.fps,c.durationMs,
                    options.estimateBytes(c.durationMs)/1024/1024)
        }
        val watcher=object:android.text.TextWatcher{
            override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){}
            override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){update()}
            override fun afterTextChanged(s:android.text.Editable?){}
        }
        start.addTextChangedListener(watcher);end.addTextChangedListener(watcher)
        var playing:VideoClip?=null
        val seek=SeekBar(activity).apply{max=1000}
        content.addView(label(activity.getString(R.string.video_conversion_scrub)));content.addView(seek)
        val buttons=LinearLayout(activity).apply{orientation=LinearLayout.HORIZONTAL}
        fun button(title:Int,action:()->Unit){buttons.addView(Button(activity).apply{setText(title);setOnClickListener{action()}},LinearLayout.LayoutParams(0,-2,1f))}
        fun position()=(duration*seek.progress/1000L).coerceIn(0,duration)
        seek.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
            override fun onProgressChanged(bar:SeekBar?,progress:Int,fromUser:Boolean){if(fromUser){playing=null;video.pause();video.seekTo(position().coerceAtMost(duration-1).toInt())}}
            override fun onStartTrackingTouch(bar:SeekBar?){}
            override fun onStopTrackingTouch(bar:SeekBar?){}
        })
        button(R.string.video_conversion_mark_start){start.setText(position().toString())}
        button(R.string.video_conversion_mark_end){end.setText(position().toString())}
        button(R.string.video_conversion_full){start.setText("0");end.setText(duration.toString())}
        content.addView(buttons)
        val play=Button(activity).apply{setText(R.string.video_conversion_play)}
        content.addView(play)
        val original=Button(activity).apply{setText(R.string.video_use_original)}
        content.addView(original)
        val compatible=Button(activity).apply{setText(R.string.video_compatible_title)}
        content.addView(compatible)
        video.setVideoURI(Uri.fromFile(source))
        video.setOnPreparedListener{mp->mp.setVolume(0f,0f);video.seekTo(0)}
        video.setOnErrorListener{_,_,_->playing=null;true} // conversion may still support a source preview cannot decode
        video.setOnCompletionListener{playing?.let{video.seekTo(it.startMs.toInt());video.start()}}
        play.setOnClickListener{
            val c=clip()
            if(c==null){update();return@setOnClickListener}
            playing=c;video.seekTo(c.startMs.toInt());video.start()
        }
        val tick=object:Runnable{
            override fun run(){
                if(closed||preview!==video)return
                val c=playing
                if(c!=null&&video.isPlaying&&video.currentPosition>=c.endMs){video.seekTo(c.startMs.toInt())}
                if(video.isPlaying)seek.progress=(video.currentPosition.toLong()*1000/duration).toInt().coerceIn(0,1000)
                main.postDelayed(this,100)
            }
        }
        main.post(tick);update()
        val scroll=ScrollView(activity).apply{addView(content)}
        val editor=AlertDialog.Builder(activity).setTitle(R.string.video_conversion_trim).setView(scroll)
            .setNegativeButton(android.R.string.cancel){_,_->close()}.setPositiveButton(R.string.video_conversion_export,null).create()
        editor.setOnCancelListener{close()}
        editor.setOnDismissListener{main.removeCallbacks(tick);video.stopPlayback();preview=null}
        dialog=editor
        compatible.setOnClickListener{
            val c=clip()
            if(c==null){update();return@setOnClickListener}
            if(c.durationMs>ShortVideoPolicy.MAX_MS){Toast.makeText(activity,R.string.video_compatible_too_long,Toast.LENGTH_LONG).show();return@setOnClickListener}
            editor.dismiss();dialog=null;export(c,compatibleOnly=true)
        }
        original.setOnClickListener{
            // Original mode deliberately ignores output size/FPS and trim, but never changes the source file.
            AlertDialog.Builder(activity).setTitle(R.string.video_use_original)
                .setMessage(R.string.video_original_notice)
                .setNegativeButton(android.R.string.cancel,null)
                .setPositiveButton(android.R.string.ok){_,_->editor.dismiss();dialog=null;useOriginal()}.show()
        }
        editor.setOnShowListener{
            editor.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{
                val c=clip()
                if(c==null){end.error=activity.getString(R.string.video_conversion_range_error,duration);return@setOnClickListener}
                editor.dismiss();dialog=null;export(c)
            }
        }
        editor.show()
    }
    private fun useOriginal(){
        val waiting=AlertDialog.Builder(activity).setTitle(R.string.video_conversion_reading)
            .setView(ProgressBar(activity)).setNegativeButton(android.R.string.cancel){_,_->close()}.create()
        waiting.setOnCancelListener{close()};dialog=waiting;waiting.show()
        worker.execute{
            val result=runCatching{source.inputStream().use{VideoWallpaperStore.stage(activity.applicationContext,it).first}}
            main.post{
                if(closed){result.getOrNull()?.let{VideoWallpaperStore.delete(activity,it)};return@post}
                result.onFailure{android.util.Log.w("DPLauncher","Original video incompatible",it);fail(R.string.video_original_failed)}
                    .onSuccess{complete(it)}
            }
        }
    }
    private fun export(clip:VideoClip,compatibleOnly:Boolean=false){
        val content=layout()
        progressView=ProgressBar(activity,null,android.R.attr.progressBarStyleHorizontal).apply{max=100;isIndeterminate=true;content.addView(this)}
        progressLabel=label(activity.getString(R.string.video_conversion_export));content.addView(progressLabel)
        val progressDialog=AlertDialog.Builder(activity).setTitle(R.string.video_conversion_export).setView(content)
            .setNegativeButton(android.R.string.cancel){_,_->close()}.create()
        progressDialog.setOnCancelListener{close()};dialog=progressDialog;progressDialog.show()
        if(compatibleOnly)startShortFallback(clip,forceProfile=true) else startExport(clip,false)
    }
    private fun startExport(clip:VideoClip,software:Boolean){
        if(closed)return
        currentClip=clip;currentSoftware=software
        val generation=++exportGeneration
        try{
            if(output.exists())check(output.delete())
            val edited=VideoTranscode.item(source,options,size,clip)
            val instance=VideoTranscode.create(activity.applicationContext,options,object:Transformer.Listener{
                    override fun onCompleted(composition:Composition,exportResult:ExportResult){
                        if(closed||generation!=exportGeneration||transformer==null)return
                        transformer=null;main.removeCallbacks(poll)
                        worker.execute{
                            val result=runCatching{
                                VideoOutputVerifier.verify(output,size,clip,options)
                                output.inputStream().use{VideoWallpaperStore.stage(activity.applicationContext,it).first}
                            }
                            main.post{
                                if(closed){result.getOrNull()?.let{VideoWallpaperStore.delete(activity,it)};directory.deleteRecursively();return@post}
                                result.onFailure{android.util.Log.w("DPLauncher","Export verification failed",it);retryExport()}.onSuccess{complete(it)}
                            }
                        }
                    }
                    override fun onError(composition:Composition,exportResult:ExportResult,exportException:ExportException){
                        if(closed||generation!=exportGeneration||transformer==null)return
                        transformer=null;main.removeCallbacks(poll)
                        android.util.Log.w("DPLauncher","Video export failed (software=$software, code="+exportException.errorCode+")",exportException)
                        retryExport()
                    }
                },software)
            transformer=instance;exportStarted=android.os.SystemClock.elapsedRealtime()
            lastAdvance=exportStarted;lastProgress=-1;lastOutputBytes=0
            instance.start(edited,output.absolutePath);main.post(poll)
        }catch(e:Exception){
            android.util.Log.w("DPLauncher","Video exporter setup failed",e)
            val failed=transformer;transformer=null;exportGeneration++;main.removeCallbacks(poll)
            runCatching{failed?.cancel()};retryExport()
        }
    }
    private fun retryExport(){
        if(closed)return
        val clip=currentClip ?: return fail()
        main.removeCallbacks(poll)
        if(!currentSoftware){
            progressView?.isIndeterminate=true
            progressLabel?.setText(R.string.video_conversion_retry)
            main.post{startExport(clip,true)}
        }else startShortFallback(clip)
    }
    private fun startShortFallback(clip:VideoClip,forceProfile:Boolean=false){
        if(closed)return
        if(clip.durationMs>ShortVideoPolicy.MAX_MS){fail(R.string.video_compatible_too_long);return}
        if(!forceProfile&&ShortVideoPolicy.eligible(size,clip,options.fps)){runCpu(clip,size,options);return}
        val (compatibleSize,compatibleOptions)=ShortVideoPolicy.compatible(size,options)
        val prompt=AlertDialog.Builder(activity).setTitle(R.string.video_compatible_title)
            .setMessage(activity.getString(R.string.video_compatible_message,compatibleSize.first,compatibleSize.second,compatibleOptions.fps,compatibleOptions.bitrateKbps))
            .setNegativeButton(android.R.string.cancel){_,_->close()}
            .setPositiveButton(android.R.string.ok){_,_->runCpu(clip,compatibleSize,compatibleOptions)}.create()
        compatibilityPrompt=prompt
        prompt.setOnDismissListener{if(compatibilityPrompt===prompt)compatibilityPrompt=null}
        prompt.setOnCancelListener{close()};prompt.show()
    }
    private fun runCpu(clip:VideoClip,actualSize:Pair<Int,Int>,actualOptions:VideoConversionOptions){
        if(closed)return
        progressLabel?.setText(R.string.video_conversion_cpu)
        progressView?.isIndeterminate=false
        progressView?.progress=0
        worker.execute{
            val result=runCatching{
                ShortVideoTranscode.export(source,output,actualOptions,actualSize,clip){value->
                    if(!closed)main.post{if(!closed)progressView?.progress=value}
                }
                VideoOutputVerifier.verify(output,actualSize,clip,actualOptions)
                output.inputStream().use{VideoWallpaperStore.stage(activity.applicationContext,it).first}
            }
            main.post{
                if(closed){result.getOrNull()?.let{VideoWallpaperStore.delete(activity,it)};directory.deleteRecursively();return@post}
                result.onFailure{
                    android.util.Log.w("DPLauncher","Bounded CPU video fallback failed",it)
                    val (nextSize,nextOptions)=ShortVideoPolicy.compatible(size,options)
                    if(actualSize!=nextSize||actualOptions!=nextOptions)startShortFallback(clip,forceProfile=true) else fail()
                }.onSuccess{complete(it)}
            }
        }
    }
    private fun fail(message:Int=R.string.video_conversion_failed){
        if(!closed&&!activity.isFinishing&&!activity.isDestroyed)Toast.makeText(activity,message,Toast.LENGTH_LONG).show()
        complete(null)
    }
    fun close(){complete(null)}
    private fun complete(id:String?){
        if(closed)return
        closed=true;main.removeCallbacksAndMessages(null)
        runCatching{transformer?.cancel()};transformer=null
        preview?.stopPlayback();preview=null
        compatibilityPrompt?.dismiss();compatibilityPrompt=null
        dialog?.dismiss();dialog=null
        worker.shutdownNow()
        directory.deleteRecursively()
        finished(id)
    }
    companion object{
        fun clearAbandoned(context:android.content.Context){
            // Only our uniquely named cache directories, never a user file or selected wallpaper.
            val pattern=Regex("video-conversion-[0-9a-f-]{36}")
            context.cacheDir.listFiles()?.filter{it.isDirectory&&pattern.matches(it.name)}?.forEach{it.deleteRecursively()}
        }
        fun choose(activity:Activity,selected:(VideoConversionOptions,Pair<Int,Int>)->Unit){
            val screen=PlatformWindow.maximumBounds(activity)
            val pref=activity.getSharedPreferences("videoConversion",Activity.MODE_PRIVATE)
            val content=LinearLayout(activity).apply{orientation=LinearLayout.VERTICAL;setPadding(24,12,24,12)}
            fun chooser(title:Int,items:List<String>,index:Int):Spinner{
                content.addView(TextView(activity).apply{setText(title)})
                return Spinner(activity).apply{
                    adapter=ArrayAdapter(activity,android.R.layout.simple_spinner_dropdown_item,items)
                    setSelection(index.coerceIn(0,items.lastIndex));content.addView(this)
                }
            }
            val scales=listOf(100,75,50)
            val fps=listOf(10,15,20,24,25,30,50,60)
            val rates=listOf(500,1000,2000,4000,8000,12000)
            val resolution=chooser(R.string.video_conversion_resolution,scales.map{scale->
                val (w,h)=VideoConversionOptions(scale=scale).dimensions(screen.width(),screen.height())
                "$scale% — ${w} × $h"
            },pref.getInt("scaleIndex",0))
            val frames=chooser(R.string.video_conversion_fps,fps.map{"$it FPS"},pref.getInt("fpsIndex",5))
            val bitrate=chooser(R.string.video_conversion_bitrate,rates.map{"$it kbps"},pref.getInt("rateIndex",3))
            val fit=chooser(R.string.video_conversion_fit,listOf(activity.getString(R.string.video_conversion_crop),activity.getString(R.string.video_conversion_letterbox)),pref.getInt("fitIndex",0))
            AlertDialog.Builder(activity).setTitle(R.string.video_conversion_settings).setView(content)
                .setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.wallpaper_video_choose){_,_->
                    val opt=VideoConversionOptions(scales[resolution.selectedItemPosition],fps[frames.selectedItemPosition],rates[bitrate.selectedItemPosition],fit.selectedItemPosition==0)
                    val dims=opt.dimensions(screen.width(),screen.height())
                    pref.edit().putInt("scaleIndex",resolution.selectedItemPosition).putInt("fpsIndex",frames.selectedItemPosition)
                        .putInt("rateIndex",bitrate.selectedItemPosition).putInt("fitIndex",fit.selectedItemPosition)
                        .putInt("width",dims.first).putInt("height",dims.second).apply()
                    selected(opt,dims)
                }.show()
        }
        fun saved(activity:Activity):Pair<VideoConversionOptions,Pair<Int,Int>>{
            val p=activity.getSharedPreferences("videoConversion",Activity.MODE_PRIVATE)
            val bounds=PlatformWindow.maximumBounds(activity)
            val opt=VideoConversionOptions(listOf(100,75,50)[p.getInt("scaleIndex",0).coerceIn(0,2)],
                listOf(10,15,20,24,25,30,50,60)[p.getInt("fpsIndex",5).coerceIn(0,7)],
                listOf(500,1000,2000,4000,8000,12000)[p.getInt("rateIndex",3).coerceIn(0,5)],p.getInt("fitIndex",0)==0)
            val stored=p.getInt("width",0) to p.getInt("height",0)
            // Honor the dimensions explicitly shown before SAF, even if the device rotates there.
            return opt to if(VideoConversionOptions.validDimensions(stored))stored else opt.dimensions(bounds.width(),bounds.height())
        }
    }
}
