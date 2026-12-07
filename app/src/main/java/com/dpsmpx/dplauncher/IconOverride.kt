// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import org.json.JSONObject

/** Personal-profile app IDs only. Null pack means explicitly use native icon. */
internal data class IconOverride(val pack:String?,val drawable:String?){
    companion object{
        private val pkgPattern=Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")
        private val drawablePattern=Regex("[a-zA-Z0-9_]{1,128}")
        fun validPackage(value:String)=value.length<=255&&pkgPattern.matches(value)
        fun validDrawable(value:String)=drawablePattern.matches(value)
    }
    fun valid()=if(pack==null)drawable==null else validPackage(pack)&&drawable!=null&&validDrawable(drawable)
}

internal object IconOverrideCodec{
    const val MAX_ENTRIES=1000
    const val MAX_PACKS=16
    private const val MAX_CHARS=512000
    private fun validId(id:String)=id.startsWith("app:")&&IconOverride.validPackage(id.removePrefix("app:"))
    private fun validate(values:Map<String,IconOverride>){
        require(values.size<=MAX_ENTRIES&&values.keys.all(::validId)&&values.values.all{it.valid()})
        require(values.values.mapNotNull{it.pack}.distinct().size<=MAX_PACKS)
    }
    fun decode(raw:String):Map<String,IconOverride>{
        require(raw.length<=MAX_CHARS)
        val root=JSONObject(raw)
        require(root.length()<=MAX_ENTRIES)
        val values=linkedMapOf<String,IconOverride>()
        for(id in root.keys()){
            val item=root.getJSONObject(id)
            val mode=item.get("mode")
            val value=when(mode){
                "system"->{require(item.length()==1);IconOverride(null,null)}
                "pack"->{require(item.length()==3);val p=item.get("pack");val d=item.get("drawable")
                    require(p is String&&d is String);IconOverride(p,d)}
                else->error("Unsupported icon override")
            }
            values[id]=value
        }
        validate(values)
        return values
    }
    fun encode(values:Map<String,IconOverride>):String{
        validate(values)
        val root=JSONObject()
        values.toSortedMap().forEach{(id,value)->
            val item=JSONObject().put("mode",if(value.pack==null)"system" else "pack")
            if(value.pack!=null)item.put("pack",value.pack).put("drawable",value.drawable)
            root.put(id,item)
        }
        return root.toString().also{require(it.length<=MAX_CHARS)}
    }
}
