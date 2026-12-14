// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.content.pm.PackageInfo
import android.util.AtomicFile
import com.dpsmpx.dplauncher.core.UpdatePolicy
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

class ReleaseUpdates(private val context:Context){
    data class Candidate(val tag:String,val version:String,val code:Long,val size:Long,val digest:String,val url:String,val prerelease:Boolean,val notes:List<com.dpsmpx.dplauncher.core.ReleaseNote> = emptyList(),val historyFloor:Long?=null)
    data class CheckResult(val candidate:Candidate?,val incomplete:Boolean)
    private val prefs=context.getSharedPreferences("updates",Context.MODE_PRIVATE)
    private val api="https://api.github.com/repos/"+UpdatePolicy.REPO+"/releases"
    private fun hex(bytes:ByteArray)=bytes.joinToString(""){String.format(Locale.ROOT,"%02x",it.toInt() and 255)}
    private fun installed():PackageInfo=context.packageManager.getPackageInfo(context.packageName,PlatformPackage.signingFlags())
    private fun signers(info:PackageInfo):Set<String> = PlatformPackage.signatures(info).mapTo(hashSetOf()){
        hex(MessageDigest.getInstance("SHA-256").digest(it.toByteArray()))
    }
    // Version/history display does not need certificates. Keep a single fresh
    // package-info snapshot for the pair; verification still uses installed().
    internal fun installedVersion():com.dpsmpx.dplauncher.core.ObservedVersion{
        val info=context.packageManager.getPackageInfo(context.packageName,0)
        return com.dpsmpx.dplauncher.core.ObservedVersion(PlatformPackage.versionCode(info),info.versionName ?: "?")
    }
    fun version()=installedVersion().name
    fun installedCode()=installedVersion().code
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
        require(c.responseCode==200){"Release server HTTP "+c.responseCode}
        return c.inputStream.use{String(PrivateStorage.readBounded(it,limit),Charsets.UTF_8)}
    }
    private fun parseReleases(raw:String,pre:Boolean):List<JSONObject> =
        if(pre){val a=JSONArray(raw);require(a.length()<=20);(0 until a.length()).map{a.getJSONObject(it)}}
        else listOf(JSONObject(raw))
    private fun releases(pre:Boolean):List<JSONObject>{
        val key=if(pre)"pre" else "stable"
        val file=AtomicFile(File(context.cacheDir,"updates-"+key+".json"))
        val url=if(pre)api+"?per_page=20" else api+"/latest"
        // Store the validator and its body together; a crash cannot pair a new
        // ETag with an old or malformed response. Old-format caches are ignored.
        val cached=runCatching{
            val obj=JSONObject(String(PrivateStorage.read(file,5*1024*1024),Charsets.UTF_8))
            val body=obj.getString("body")
            require(body.toByteArray(Charsets.UTF_8).size<=2*1024*1024)
            val parsed=parseReleases(body,pre)
            val etag=obj.optString("etag").takeIf{UpdatePolicy.validEtag(it)}
            parsed to etag
        }.getOrNull()
        return request(url,cached?.second,"application/vnd.github+json"){c->
            if(c.responseCode==304&&cached?.second!=null)cached.first
            else if(c.responseCode==404&&!pre){file.delete();emptyList()}
            else{
                val text=body(c,2*1024*1024)
                val parsed=parseReleases(text,pre)
                val etag=c.getHeaderField("ETag")?.takeIf{UpdatePolicy.validEtag(it)}
                // Cache failure must not discard a valid live response.
                runCatching{
                    val bytes=JSONObject().put("body",text).put("etag",etag ?: "").toString().toByteArray(Charsets.UTF_8)
                    PrivateStorage.write(file,bytes,5*1024*1024)
                }.onFailure{file.delete()}
                parsed
            }
        }
    }
    fun findUpdate(pre:Boolean):CheckResult{
        val code=PlatformPackage.versionCode(installed())
        val result=scanReleases(retryNetwork{releases(pre)},pre,code){url->retryNetwork{request(url){body(it,32768)}}}
        // A partial scan is not evidence that the latest release was checked.
        if(!result.incomplete)prefs.edit().putLong("lastCheck",System.currentTimeMillis()).apply()
        return result
    }
    /** One bounded retry for transient I/O only; never retry invalid identity or cancellation. */
    private fun <T> retryNetwork(action:()->T):T{
        try{return action()}catch(e:java.io.IOException){
            if(Thread.currentThread().isInterrupted||e is java.io.InterruptedIOException&&e !is java.net.SocketTimeoutException)throw e
            Thread.sleep(250)
            return action()
        }
    }
    /** Keep release parsing independent of live network I/O for deterministic QA. */
    internal fun scanReleases(items:List<JSONObject>,pre:Boolean,installedCode:Long,
        readMetadata:(String)->String):CheckResult{
        val candidates=mutableListOf<Candidate>()
        var incomplete=false
        for(r in items){
            if(Thread.currentThread().isInterrupted)throw InterruptedException()
            if(r.opt("draft")==true)continue
            val tag=r.opt("tag_name") as? String ?: continue
            if(!UpdatePolicy.validTag(tag))continue
            val draft=r.opt("draft") as? Boolean
            val prerelease=r.opt("prerelease") as? Boolean
            if(draft==null||prerelease==null){incomplete=true;continue}
            // A development tag must never leak into the stable channel.
            if(!pre&&(prerelease||tag.contains("-dev.")))continue
            val assets=r.optJSONArray("assets") ?: continue
            val entries=(0 until assets.length()).mapNotNull{assets.optJSONObject(it)}
            val metas=entries.filter{it.opt("name")==UpdatePolicy.META}
            val apks=entries.filter{it.opt("name")==UpdatePolicy.APK}
            if(metas.isEmpty()&&apks.isEmpty())continue // source-only release
            if(metas.size!=1||apks.size!=1){incomplete=true;continue}
            val meta=metas.single();val apk=apks.single()
            val mu=meta.opt("browser_download_url") as? String
            val au=apk.opt("browser_download_url") as? String
            if(mu==null||au==null||!UpdatePolicy.validAsset(mu,tag,UpdatePolicy.META)||
                !UpdatePolicy.validAsset(au,tag,UpdatePolicy.APK)){incomplete=true;continue}
            try{
                val m=JSONObject(readMetadata(mu))
                if(Thread.currentThread().isInterrupted)throw InterruptedException()
                val version=m.get("versionName") as? String ?: error("Invalid version")
                val remote=UpdatePolicy.integer(m.opt("versionCode")) ?: error("Invalid code")
                val size=UpdatePolicy.integer(m.opt("size")) ?: error("Invalid size")
                val digest=m.get("sha256") as? String ?: error("Invalid digest")
                // Validate identity even for installed/older releases; never accept
                // malformed metadata as evidence of a complete scan.
                require(UpdatePolicy.integer(m.opt("schema"))==1L&&m.opt("package")==context.packageName&&
                    m.opt("tag")==tag&&m.opt("apk")==UpdatePolicy.APK&&UpdatePolicy.integer(apk.opt("size"))==size&&
                    UpdatePolicy.validCandidate(tag,version,remote,size,digest,au,0))
                if(UpdatePolicy.newer(remote,installedCode)){
                    val notes=ReleaseNoteParser.parse(m,remote,version)
                    val floor=com.dpsmpx.dplauncher.core.ReleaseHistory.coverageFloor(notes,UpdatePolicy.integer(m.opt("historyAfterCode")))
                    candidates.add(Candidate(tag,version,remote,size,digest,au,prerelease,notes,floor))
                }
            }catch(e:Exception){
                if(e is InterruptedException||Thread.currentThread().isInterrupted)throw e
                incomplete=true
            }
        }
        // Never choose between different APKs sharing the highest versionCode.
        val highest=candidates.maxOfOrNull{it.code}
        val best=candidates.filter{it.code==highest}.groupBy{it.copy(notes=emptyList(),historyFloor=null)}.values.map{group->group.maxBy{it.notes.size}}
        return CheckResult(best.singleOrNull(),incomplete||best.size>1)
    }
    private fun verify(candidate:Candidate,file:File){
        val actual=installed()
        require(UpdatePolicy.validCandidate(candidate.tag,candidate.version,candidate.code,candidate.size,candidate.digest,candidate.url,PlatformPackage.versionCode(actual)))
        require(file.isFile&&file.length()==candidate.size)
        require(file.inputStream().use{UpdatePolicy.matches(it,candidate.size,candidate.digest)}){"APK content mismatch"}
        val archive=context.packageManager.getPackageArchiveInfo(file.absolutePath,PlatformPackage.signingFlags()) ?: error("Invalid APK")
        require(archive.packageName==actual.packageName&&PlatformPackage.versionCode(archive)==candidate.code&&archive.versionName==candidate.version&&
            UpdatePolicy.newer(PlatformPackage.versionCode(archive),PlatformPackage.versionCode(actual))&&UpdatePolicy.sameSigners(signers(actual),signers(archive))){"APK identity or certificate mismatch"}
    }
    private fun directory()=File(context.cacheDir,"verified-updates").apply{
        kotlin.check(isDirectory||mkdirs()){"Cannot create update cache"}
    }
    private fun destination(candidate:Candidate)=File(directory(),UpdatePolicy.fileName(candidate.digest))
    fun verified(candidate:Candidate):File=synchronized(LOCK){
        destination(candidate).also{verify(candidate,it)}
    }
    fun download(candidate:Candidate):File=synchronized(LOCK){
        require(UpdatePolicy.validCandidate(candidate.tag,candidate.version,candidate.code,candidate.size,candidate.digest,candidate.url,PlatformPackage.versionCode(installed())))
        val dir=directory()
        val dest=destination(candidate)
        if(dest.isFile&&runCatching{verify(candidate,dest)}.isSuccess)return@synchronized dest
        val tmp=File.createTempFile("download-",".apk",dir)
        try{
            val digest=MessageDigest.getInstance("SHA-256")
            val count=request(candidate.url){c->
                require(c.responseCode==200)
                require(c.contentLengthLong<0||c.contentLengthLong==candidate.size)
                c.inputStream.use{input->tmp.outputStream().use{output->
                    val b=ByteArray(32768);var count=0L
                    while(true){
                        if(Thread.currentThread().isInterrupted)error("Cancelled")
                        val n=input.read(b);if(n<0)break
                        require(n>0&&n<=candidate.size-count)
                        count+=n;digest.update(b,0,n);output.write(b,0,n)
                    }
                    output.fd.sync()
                    count
                }}
            }
            require(count==candidate.size&&hex(digest.digest())==candidate.digest)
            verify(candidate,tmp)
            kotlin.check(tmp.renameTo(dest)){"Cannot publish verified APK"}
            // Never replace another digest under a URI already granted to the installer.
            // Keep at most two other verified files; abandoned temporary downloads are disposable.
            dir.listFiles()?.filter{it!=dest&&UpdatePolicy.fileDigest(it.name)!=null}
                ?.sortedByDescending{it.lastModified()}?.drop(2)?.forEach{it.delete()}
            dir.listFiles()?.filter{it.name.startsWith("download-")&&it.name.endsWith(".apk")&&it!=tmp}?.forEach{it.delete()}
            dest
        }finally{tmp.delete()}
    }
    companion object{private val LOCK=Any()}
}
