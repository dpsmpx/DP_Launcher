// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.PackageInfo
import android.util.AtomicFile
import com.dpsmpx.dplauncher.core.UpdatePolicy
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

class ReleaseUpdates(private val context:Context){
    data class Candidate(val tag:String,val version:String,val code:Long,val size:Long,val digest:String,val url:String,val prerelease:Boolean)
    private val prefs=context.getSharedPreferences("updates",Context.MODE_PRIVATE)
    private val api="https://api.github.com/repos/"+UpdatePolicy.REPO+"/releases"
    private fun hex(bytes:ByteArray)=bytes.joinToString(""){String.format(Locale.ROOT,"%02x",it.toInt() and 255)}
    private fun installed():PackageInfo=context.packageManager.getPackageInfo(context.packageName,PlatformPackage.signingFlags())
    private fun signers(info:PackageInfo):Set<String> = PlatformPackage.signatures(info).mapTo(hashSetOf()){
        hex(MessageDigest.getInstance("SHA-256").digest(it.toByteArray()))
    }
    fun version()=installed().versionName ?: "?"
    private fun <T> request(url:String,etag:String?=null,accept:String="application/octet-stream",read:(HttpURLConnection)->T):T{
        var next=url
        repeat(6){
            require(UpdatePolicy.allowedRedirect(next))
            val c=URL(next).openConnection() as HttpURLConnection
            try{
                c.instanceFollowRedirects=false;c.connectTimeout=10000;c.readTimeout=20000
                c.setRequestProperty("User-Agent","DP-Launcher");c.setRequestProperty("Accept",accept)
                if(etag!=null&&next==url)c.setRequestProperty("If-None-Match",etag)
                val code=c.responseCode
                if(code in listOf(301,302,303,307,308)){
                    next=URL(URL(next),c.getHeaderField("Location") ?: error("Missing redirect")).toString()
                }else return read(c)
            }finally{c.disconnect()}
        }
        error("Too many redirects")
    }
    private fun body(c:HttpURLConnection,limit:Int):String{
        require(c.responseCode==200)
        return c.inputStream.use{input->
            val out=ByteArrayOutputStream();val buffer=ByteArray(8192)
            while(true){val n=input.read(buffer);if(n<0)break;require(out.size()+n<=limit);out.write(buffer,0,n)}
            out.toString("UTF-8")
        }
    }
    private fun releases(pre:Boolean):List<JSONObject>{
        val key=if(pre)"pre" else "stable"
        val file=AtomicFile(File(context.cacheDir,"updates-"+key+".json"))
        val url=if(pre)api+"?per_page=20" else api+"/latest"
        val cached=runCatching{String(file.readFully(),Charsets.UTF_8)}.getOrNull()
        val raw=request(url,if(cached!=null)prefs.getString("etag-"+key,null)else null,"application/vnd.github+json"){c->
            if(c.responseCode==304&&cached!=null)cached
            else if(c.responseCode==404&&!pre)"{}"
            else{
                val text=body(c,2*1024*1024)
                val stream=file.startWrite()
                try{stream.write(text.toByteArray(Charsets.UTF_8));file.finishWrite(stream)}
                catch(e:Exception){file.failWrite(stream);throw e}
                prefs.edit().putString("etag-"+key,c.getHeaderField("ETag")).apply()
                text
            }
        }
        return if(pre){val a=JSONArray(raw);(0 until a.length()).map{a.getJSONObject(it)}}else listOf(JSONObject(raw))
    }
    fun check(pre:Boolean):Candidate?{
        val code=PlatformPackage.versionCode(installed())
        val candidates=mutableListOf<Candidate>()
        for(r in releases(pre)){
            if(r.optBoolean("draft")||(!pre&&r.optBoolean("prerelease")))continue
            val tag=r.optString("tag_name")
            if(!UpdatePolicy.validTag(tag))continue
            val assets=r.optJSONArray("assets") ?: continue
            fun asset(name:String):JSONObject?=(0 until assets.length()).map{assets.getJSONObject(it)}.singleOrNull{it.optString("name")==name}
            val meta=asset(UpdatePolicy.META) ?: continue
            val apk=asset(UpdatePolicy.APK) ?: continue
            val mu=meta.optString("browser_download_url");val au=apk.optString("browser_download_url")
            if(!UpdatePolicy.validAsset(mu,tag,UpdatePolicy.META)||!UpdatePolicy.validAsset(au,tag,UpdatePolicy.APK))continue
            val m=JSONObject(request(mu){body(it,32768)})
            val version=m.getString("versionName");val remote=m.getLong("versionCode");val size=m.getLong("size");val digest=m.getString("sha256")
            if(m.getInt("schema")!=1||m.getString("package")!=context.packageName||m.getString("tag")!=tag||tag!="v"+version||
                m.getString("apk")!=UpdatePolicy.APK||size !in 1..UpdatePolicy.MAX_APK||apk.optLong("size")!=size||!UpdatePolicy.validDigest(digest)||!UpdatePolicy.newer(remote,code))continue
            candidates.add(Candidate(tag,version,remote,size,digest,au,r.optBoolean("prerelease")))
        }
        prefs.edit().putLong("lastCheck",System.currentTimeMillis()).apply()
        return candidates.maxByOrNull{it.code}
    }
    fun download(candidate:Candidate):File{
        require(UpdatePolicy.validAsset(candidate.url,candidate.tag,UpdatePolicy.APK)&&UpdatePolicy.validDigest(candidate.digest))
        val dir=File(context.cacheDir,"verified-updates").apply{mkdirs()}
        dir.listFiles()?.forEach{it.delete()}
        val tmp=File.createTempFile("download-",".apk",dir)
        try{
            val digest=MessageDigest.getInstance("SHA-256")
            val count=request(candidate.url){c->
                require(c.responseCode==200)
                c.inputStream.use{input->tmp.outputStream().use{output->
                    val b=ByteArray(32768);var count=0L
                    while(true){
                        if(Thread.currentThread().isInterrupted)error("Cancelled")
                        val n=input.read(b);if(n<0)break;count+=n
                        require(count<=candidate.size&&count<=UpdatePolicy.MAX_APK)
                        digest.update(b,0,n);output.write(b,0,n)
                    }
                    count
                }}
            }
            require(count==candidate.size&&hex(digest.digest())==candidate.digest)
            val actual=installed()
            val archive=context.packageManager.getPackageArchiveInfo(tmp.absolutePath,PlatformPackage.signingFlags()) ?: error("Invalid APK")
            require(archive.packageName==actual.packageName&&PlatformPackage.versionCode(archive)==candidate.code&&archive.versionName==candidate.version&&
                UpdatePolicy.newer(PlatformPackage.versionCode(archive),PlatformPackage.versionCode(actual))&&UpdatePolicy.sameSigners(signers(actual),signers(archive))){"APK identity or certificate mismatch"}
            val dest=File(dir,"dp-launcher.apk")
            check(tmp.renameTo(dest))
            return dest
        }finally{tmp.delete()}
    }
}
