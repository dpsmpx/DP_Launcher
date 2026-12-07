// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.util.Locale

/** Static icon mappings only. No package code, network or broad visibility permission. */
internal class IconPack private constructor(
    private val resources:Resources,
    private val packageName:String,
    private val mappings:Map<String,String>
){
    fun drawable(component:ComponentName):Drawable?=runCatching{
        val name=mappings[component.flattenToString()] ?: return null
        drawable(name)
    }.getOrNull()
    fun drawable(name:String):Drawable?=runCatching{
        if(!IconOverride.validDrawable(name))return null
        val id=resources.getIdentifier(name,"drawable",packageName)
        if(id==0)null else resources.getDrawable(id,null)
    }.getOrNull()
    fun names(query:String,limit:Int=80):List<String>{
        val q=query.trim().lowercase(Locale.ROOT)
        return mappings.values.asSequence().distinct().filter{q in it.lowercase(Locale.ROOT)}.sorted().take(limit.coerceIn(1,100)).toList()
    }
    fun mappedName(component:ComponentName)=mappings[component.flattenToString()]

    companion object{
        private val actions=listOf("org.adw.launcher.THEMES","com.novalauncher.THEME",
            "com.gau.go.launcherex.theme","com.anddoes.launcher.THEME","com.teslacoilsw.launcher.THEME")
        private val resourceName=Regex("[a-zA-Z0-9_]{1,128}")
        private const val MAX_EVENTS=250000
        private const val MAX_MAPPINGS=30000

        fun discover(context:Context):List<Pair<String,String>>{
            val pm=context.packageManager
            val result=linkedMapOf<String,String>()
            for(action in actions){
                val list=runCatching{pm.queryIntentActivities(Intent(action),0)}.getOrDefault(emptyList())
                for(info in list){
                    val app=info.activityInfo.applicationInfo
                    if(app.packageName!=context.packageName)
                        result[app.packageName]=runCatching{app.loadLabel(pm).toString()}.getOrDefault(app.packageName)
                }
            }
            return result.toList().sortedWith(compareBy<Pair<String,String>>{it.second.lowercase(Locale.ROOT)}.thenBy{it.first})
        }

        fun load(context:Context,packageName:String):IconPack?{
            if(packageName.isBlank())return null
            return runCatching{
                val res=context.packageManager.getResourcesForApplication(packageName)
                val xmlId=res.getIdentifier("appfilter","xml",packageName)
                val mappings=if(xmlId!=0)res.getXml(xmlId).use{parse(it)}
                else res.assets.open("appfilter.xml").use{stream->
                    val parser=Xml.newPullParser()
                    parser.setInput(stream,"UTF-8")
                    parse(parser)
                }
                IconPack(res,packageName,mappings)
            }.getOrNull()
        }

        internal fun parse(parser:XmlPullParser,maxEvents:Int=MAX_EVENTS,maxMappings:Int=MAX_MAPPINGS):Map<String,String>{
            val mappings=linkedMapOf<String,String>()
            var events=0
            while(parser.eventType!=XmlPullParser.END_DOCUMENT){
                require(++events<=maxEvents){"Icon pack XML event limit"}
                if(parser.eventType==XmlPullParser.START_TAG&&parser.name=="item"){
                    val raw=parser.getAttributeValue(null,"component").orEmpty().trim()
                    val name=parser.getAttributeValue(null,"drawable").orEmpty().trim()
                    if(raw.length<=512&&raw.startsWith("ComponentInfo{")&&raw.endsWith("}")&&resourceName.matches(name)){
                        val flat=raw.removePrefix("ComponentInfo{").removeSuffix("}")
                        val component=ComponentName.unflattenFromString(flat)
                        if(component!=null&&component.packageName.isNotBlank()&&component.className.isNotBlank()){
                            val key=component.flattenToString()
                            if(key !in mappings){
                                require(mappings.size<maxMappings){"Icon pack mapping limit"}
                                mappings[key]=name
                            }
                        }
                    }
                }
                parser.next()
            }
            return mappings
        }
    }
}
