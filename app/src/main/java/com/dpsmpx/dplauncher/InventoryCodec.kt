// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher
import com.dpsmpx.dplauncher.core.*
import org.json.JSONArray
import org.json.JSONObject

enum class InventoryFormat(val extension:String,val mime:String){JSON("json","application/json"),CSV("csv","text/csv"),TXT("txt","text/plain")}
object InventoryCodec {
    fun encode(items:List<InventoryItem>,format:InventoryFormat):String=when(format){
        InventoryFormat.CSV->Inventory.writeDelimited(items,',')
        InventoryFormat.TXT->Inventory.writeDelimited(items,'\t')
        InventoryFormat.JSON->JSONObject().put("type","dp-launcher-inventory").put("schema",1).put("coverage","visible launchable packages in current profile")
            .put("apps",JSONArray(Inventory.validate(items).map{
                JSONObject().put("package",it.packageName).put("label",it.label).put("installerPackage",it.installerPackage).put("installerLabel",it.installerLabel)
            })).toString(2)
    }
    fun decode(raw:String):List<InventoryItem>{
        val s=raw.removePrefix("\uFEFF").trim()
        return if(s.startsWith("{")){
            val root=JSONObject(s)
            require(root.getString("type")=="dp-launcher-inventory"&&root.getInt("schema")==1)
            val a=root.getJSONArray("apps");require(a.length()<=Inventory.LIMIT)
            Inventory.validate((0 until a.length()).map{i->a.getJSONObject(i).let{
                InventoryItem(it.getString("package"),it.optString("label"),it.optString("installerPackage"),it.optString("installerLabel"))
            }})
        }else Inventory.readDelimited(s,if(s.lineSequence().firstOrNull()?.contains('\t')==true)'\t' else ',')
    }
}
